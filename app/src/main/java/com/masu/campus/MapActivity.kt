package com.masu.campus

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MapActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startLocationUpdates()
        } else {
            Toast.makeText(this, "未授予定位权限，无法显示实时位置", Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                setSupportZoom(true)
                allowFileAccess = true
                allowContentAccess = true
                allowFileAccessFromFileURLs = true
                allowUniversalAccessFromFileURLs = true
                cacheMode = WebSettings.LOAD_NO_CACHE 
            }
            
            webViewClient = WebViewClient()
            
            // 方便你在 Logcat 中直接看到前端 JS 的报错和 console.log
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage?): Boolean {
                    message?.let {
                        android.util.Log.d("WebViewConsole", "${it.message()} -- Line: ${it.lineNumber()}")
                    }
                    return true
                }
            }
        }

        setContentView(webView)
        webView.loadUrl("file:///android_asset/map.html")

        checkAndRequestLocationPermission()
    }

    private fun checkAndRequestLocationPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        
        val isGpsEnabled = locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        val isNetworkEnabled = locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true

        if (!isGpsEnabled && !isNetworkEnabled) {
            Toast.makeText(this, "请先在手机设置中打开GPS定位服务", Toast.LENGTH_LONG).show()
            return
        }

        try {
            // 【优化1】先获取一次最后已知的位置，实现秒级响应，不用干等卫星信号
            val lastLocation = locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            
            lastLocation?.let {
                updateLocationToWeb(it.latitude, it.longitude)
            }

            // 定义监听器
            locationListener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    updateLocationToWeb(location.latitude, location.longitude)
                }
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }

            // 【优化2】同时注册 GPS 和网络定位，确保室内或刚出门时也能平稳获取位置
            val listener = locationListener!!
            if (isGpsEnabled) {
                locationManager?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 1f, listener)
            }
            if (isNetworkEnabled) {
                locationManager?.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 1f, listener)
            }

        } catch (e: Exception) {
            Toast.makeText(this, "定位监听失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateLocationToWeb(lat: Double, lng: Double) {
        webView.evaluateJavascript("updateLocation($lat, $lng);", null)
    }

    override fun onDestroy() {
        super.onDestroy()
        // 【优化3】退出页面时务必移除定位监听和销毁 WebView，防止内存泄漏和后台耗电
        locationListener?.let {
            locationManager?.removeUpdates(it)
        }
        locationManager = null
        
        webView.stopLoading()
        webView.destroy()
    }
}
