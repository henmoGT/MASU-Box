package com.masu.campus

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiNetworkSuggestion
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.util.Log

class WifiSuggestionManager(private val context: Context) {

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    fun addMasuSuggestion(): SuggestionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return SuggestionResult.Failure("当前系统版本低于 Android 10，不支持 Wi-Fi Suggestion")
        }

        try {
            val suggestion = WifiNetworkSuggestion.Builder()
                .setSsid("MASU")
                .setIsAppInteractionRequired(false)
                .build()

            val suggestionsList = listOf(suggestion)
            val status = wifiManager.addNetworkSuggestions(suggestionsList)

            return if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
                Log.d(TAG, "Successfully added MASU network suggestion")
                SuggestionResult.Success("已向 Android 系统提交 MASU 网络建议。系统将决定是否自动连接。若未自动连接，请手动连接。")
            } else {
                Log.w(TAG, "Failed to add MASU network suggestion, status code: $status")
                SuggestionResult.Failure("提交 Wi-Fi 建议失败 (错误码: $status)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error adding network suggestion", e)
            return SuggestionResult.Failure("提交 Wi-Fi 建议引发异常: ${e.localizedMessage}")
        }
    }

    fun openWifiSettings() {
        val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    sealed class SuggestionResult {
        data class Success(val message: String) : SuggestionResult()
        data class Failure(val message: String) : SuggestionResult()
    }

    companion object {
        private const val TAG = "WifiSuggestionManager"
    }
}
