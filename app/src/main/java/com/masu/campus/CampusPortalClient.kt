package com.masu.campus

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

sealed class PortalState {
    object Authenticated : PortalState()
    object LoginRequired : PortalState()
    data class Unreachable(val reason: String) : PortalState()
    data class Unknown(val message: String) : PortalState()
}

sealed class AuthResult {
    object Success : AuthResult()
    data class Failed(val message: String) : AuthResult()
}

class CampusPortalClient {

    companion object {
        private const val TAG = "CampusPortalClient"
        const val PRIMARY_PORTAL_URL = "http://192.168.248.248/"
        const val BACKUP_PORTAL_URL = "http://172.25.5.250/"
        private const val TIMEOUT_MS = 5000
        private const val ENCODING_GB2312 = "GB2312"
    }

    init {
        // 确保全局 CookieManager 生效
        if (CookieHandler.getDefault() == null) {
            val cookieManager = CookieManager()
            cookieManager.setCookiePolicy(CookiePolicy.ACCEPT_ALL)
            CookieHandler.setDefault(cookieManager)
        }
    }

    /**
     * 检测 Portal 页面状态（在 Dispatchers.IO 挂起）
     */
    suspend fun checkPortalState(): PortalState = withContext(Dispatchers.IO) {
        // 先检测主 Portal 192.168.248.248
        val primaryResult = fetchPortalPage(PRIMARY_PORTAL_URL)
        if (primaryResult is FetchResult.Success) {
            return@withContext parsePageContent(primaryResult.content)
        }

        // 主 Portal 连不上，检测备用地址 172.25.5.250
        val backupResult = fetchPortalPage(BACKUP_PORTAL_URL)
        if (backupResult is FetchResult.Success) {
            val parsed = parsePageContent(backupResult.content)
            if (parsed is PortalState.Authenticated || parsed is PortalState.LoginRequired) {
                return@withContext parsed
            }
            return@withContext PortalState.Unreachable("备用地址 172.25.5.250 可达，但页面并非认证 Portal")
        }

        // 两者均连接超时或出错
        val errReason = (primaryResult as? FetchResult.Error)?.message ?: "网络超时"
        return@withContext PortalState.Unreachable(
            "已连接 MASU，但 Portal 网关不可访问。\n错误细节: $errReason\n" +
                    "请检查：1. 是否开启 VPN 2. 是否开启代理 3. 是否开启网络加速软件。"
        )
    }

    /**
     * 执行 Portal 登录请求
     */
    suspend fun performLogin(username: String, rawPass: String): AuthResult = withContext(Dispatchers.IO) {
        try {
            val encryptedPass = encryptPassword(rawPass)

            // 构建 Form 提交参数 (GB2312 编码 + URLEncoder)
            val params = mapOf(
                "DDDDD" to username,
                "upass" to encryptedPass,
                "R1" to "0",
                "R2" to "1",
                "para" to "00",
                "0MKKey" to "123456",
                "R6" to "1"
            )

            val postData = params.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, ENCODING_GB2312)}=${URLEncoder.encode(v, ENCODING_GB2312)}"
            }.toByteArray(charset(ENCODING_GB2312))

            val url = URL(PRIMARY_PORTAL_URL)
            val conn = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=GB2312")
                setRequestProperty("Content-Length", postData.size.toString())
            }

            conn.outputStream.use { os ->
                os.write(postData)
                os.flush()
            }

            val responseCode = conn.responseCode
            Log.d(TAG, "POST Portal responseCode: $responseCode")
            conn.disconnect()

            // 登录后再次 GET 页面验证真实状态
            kotlinx.coroutines.delay(300)
            return@withContext verifyLoginSuccess()

        } catch (e: Exception) {
            Log.e(TAG, "Login post exception", e)
            return@withContext AuthResult.Failed("登录请求失败: ${e.localizedMessage}")
        }
    }

    private suspend fun verifyLoginSuccess(): AuthResult {
        return when (val state = checkPortalState()) {
            is PortalState.Authenticated -> AuthResult.Success
            is PortalState.LoginRequired -> AuthResult.Failed("认证失败：账号或密码错误，或 Portal 拒绝连接")
            is PortalState.Unreachable -> AuthResult.Failed("认证提交后断开: ${state.reason}")
            is PortalState.Unknown -> AuthResult.Failed("认证状态未知: ${state.message}")
        }
    }

    private fun fetchPortalPage(targetUrl: String): FetchResult {
        return try {
            val url = URL(targetUrl)
            // 严格使用 Proxy.NO_PROXY
            val conn = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = true

            val code = conn.responseCode
            if (code == 200) {
                val sb = StringBuilder()
                BufferedReader(InputStreamReader(conn.inputStream, charset(ENCODING_GB2312))).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        sb.append(line).append("\n")
                    }
                }
                conn.disconnect()
                FetchResult.Success(sb.toString())
            } else {
                conn.disconnect()
                FetchResult.Error("HTTP 状态码错误: $code")
            }
        } catch (e: Exception) {
            FetchResult.Error(e.localizedMessage ?: "连接超时")
        }
    }

    private fun parsePageContent(htmlContent: String): PortalState {
        return when {
            htmlContent.contains("上网信息") || htmlContent.contains("注销") || htmlContent.contains("Logout") -> {
                PortalState.Authenticated
            }
            htmlContent.contains("DDDDD") || htmlContent.contains("upass") || htmlContent.contains("0MKKey") -> {
                PortalState.LoginRequired
            }
            else -> {
                PortalState.Unknown("未在返回页面中识别到 Portal 关键字")
            }
        }
    }

    /**
     * 计算规则: MD5("2" + rawPassword + "12345678") + "12345678" + "2"
     */
    private fun encryptPassword(password: String): String {
        val pid = "2"
        val calg = "12345678"
        val rawStr = pid + password + calg
        val md5Hex = md5(rawStr)
        return md5Hex + calg + pid
    }

    private fun md5(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private sealed class FetchResult {
        data class Success(val content: String) : FetchResult()
        data class Error(val message: String) : FetchResult()
    }
}
