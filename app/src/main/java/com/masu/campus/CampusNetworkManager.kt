package com.masu.campus

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat

sealed class WifiCheckResult {
    data class Connected(val ssid: String, val network: android.net.Network) : WifiCheckResult()
    data class NotConnectedToTarget(val currentSsid: String) : WifiCheckResult()
    object NoWifiConnected : WifiCheckResult()
    data class PermissionDenied(val missingPermissions: List<String>) : WifiCheckResult()
    object LocationDisabled : WifiCheckResult()
}

class CampusNetworkManager(private val context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val locationManager =
        context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    /**
     * 检查 Wi-Fi 连接状态与权限
     */
    fun checkWifiState(targetSsid: String = "MASU"): WifiCheckResult {
        // 1. 检查权限
        val missingPermissions = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }
        if (missingPermissions.isNotEmpty()) {
            return WifiCheckResult.PermissionDenied(missingPermissions)
        }

        // 2. 检查系统定位总开关（Android 读取 SSID 需定位开启）
        val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val isNetworkLocEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        if (!isGpsEnabled && !isNetworkLocEnabled) {
            return WifiCheckResult.LocationDisabled
        }

        // 3. 检查当前活跃网络是否为 Wi-Fi
        val activeNetwork = connectivityManager.activeNetwork ?: return WifiCheckResult.NoWifiConnected
        val caps = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return WifiCheckResult.NoWifiConnected

        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return WifiCheckResult.NoWifiConnected
        }

        // 4. 读取 SSID
        val ssid = getCurrentSsid(caps)

        val cleanSsid = ssid.replace("\"", "").trim()
        return if (cleanSsid.equals(targetSsid, ignoreCase = true)) {
            WifiCheckResult.Connected(cleanSsid, activeNetwork)
        } else {
            WifiCheckResult.NotConnectedToTarget(cleanSsid)
        }
    }

    private fun getCurrentSsid(caps: NetworkCapabilities): String {
        var ssid = "<unknown ssid>"

        // Android 10+ 优先从 NetworkCapabilities 提取 WifiInfo
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val transportInfo = caps.transportInfo
            if (transportInfo is WifiInfo) {
                ssid = transportInfo.ssid
            }
        }

        // 回退到 WifiManager 获取
        if (ssid == "<unknown ssid>" || ssid == WifiManager.UNKNOWN_SSID) {
            @Suppress("DEPRECATION")
            val connectionInfo = wifiManager.connectionInfo
            if (connectionInfo != null && connectionInfo.ssid != WifiManager.UNKNOWN_SSID) {
                ssid = connectionInfo.ssid
            }
        }

        return ssid
    }

    /**
     * 可选的网络绑定诊断（失败不会抛出崩溃，仅用于记录或临时辅助）
     */
    fun bindNetworkSafely(network: android.net.Network?): Boolean {
        return try {
            connectivityManager.bindProcessToNetwork(network)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun unbindNetworkSafely() {
        try {
            connectivityManager.bindProcessToNetwork(null)
        } catch (_: Exception) {}
    }
}
