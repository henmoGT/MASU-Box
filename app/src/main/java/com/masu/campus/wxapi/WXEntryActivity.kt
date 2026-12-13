package com.masu.campus.wxapi

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.tencent.mm.opensdk.constants.ConstantsAPI
import com.tencent.mm.opensdk.modelbase.BaseReq
import com.tencent.mm.opensdk.modelbase.BaseResp
import com.tencent.mm.opensdk.openapi.IWXAPI
import com.tencent.mm.opensdk.openapi.IWXAPIEventHandler
import com.tencent.mm.opensdk.openapi.WXAPIFactory

class WXEntryActivity : Activity(), IWXAPIEventHandler {

    companion object {
        private const val TAG = "WXEntryActivity"
    }

    private lateinit var wxApi: IWXAPI

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        wxApi = WXAPIFactory.createWXAPI(this, "wx825eebb35087d0e2", false)
        try {
            wxApi.handleIntent(intent, this)
        } catch (e: Exception) {
            Log.e(TAG, "handleIntent error", e)
            finish()
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        try {
            wxApi.handleIntent(intent, this)
        } catch (e: Exception) {
            Log.e(TAG, "onNewIntent handleIntent error", e)
            finish()
        }
    }

    override fun onReq(req: BaseReq?) {
        finish()
    }

    override fun onResp(resp: BaseResp?) {
        if (resp?.type == ConstantsAPI.COMMAND_LAUNCH_WX_MINIPROGRAM) {
            val launchMiniProResp = resp as? com.tencent.mm.opensdk.modelbiz.WXLaunchMiniProgram.Resp
            val extraData = launchMiniProResp?.extMsg
            Log.d(TAG, "LaunchMiniProgram resp errCode=${resp.errCode}, errStr=${resp.errStr}, ext=$extraData")

            if (resp.errCode == BaseResp.ErrCode.ERR_OK) {
                finish()
                return
            }
        } else {
            Log.d(TAG, "WeChat resp type=${resp?.type}, errCode=${resp?.errCode}, errStr=${resp?.errStr}")
        }

        // 记录具体错误码，便于排查是未关联小程序还是签名/缓存校验未通过
        showChoiceDialog(resp?.errCode, resp?.errStr)
    }

    private fun showChoiceDialog(errCode: Int? = null, errStr: String? = null) {
        if (isFinishing || isDestroyed) return

        val reasonHint = buildString {
            append("当前小程序跳转未成功，通常是因为尚未与目标小程序完成微信开放平台关联，或本地签名校验未生效。")
            if (errCode != null) {
                append("\n\n错误码：$errCode")
                if (!errStr.isNullOrBlank()) {
                    append("（$errStr）")
                }
            }
            append("\n\n请问您希望留在微信，还是返回马院汇？")
        }

        AlertDialog.Builder(this)
            .setTitle("温馨提示")
            .setMessage(reasonHint)
            .setCancelable(false)
            .setPositiveButton("留在微信") { _, _ ->
                try {
                    val intent = packageManager.getLaunchIntentForPackage("com.tencent.mm")
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intent)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to open WeChat", e)
                }
                finish()
            }
            .setNegativeButton("返回马院汇") { _, _ ->
                finish()
            }
            .show()
    }
}
