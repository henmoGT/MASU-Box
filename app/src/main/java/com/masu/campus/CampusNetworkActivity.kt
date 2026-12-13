package com.masu.campus

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.MasuTopBar
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.AppUiStyle
import com.masu.campus.ui.theme.ThemePrefs
import kotlinx.coroutines.launch

class CampusNetworkActivity : ComponentActivity() {

    private lateinit var networkManager: CampusNetworkManager
    private val portalClient = CampusPortalClient()

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        if (allGranted) {
            Toast.makeText(this, "已获得必要权限，请重新操作", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "需要定位权限才能检测校园网 Wi-Fi", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        networkManager = CampusNetworkManager(this)

        setContent {
            val isDarkTheme = ThemePrefs.resolveForActivity(this, isSystemInDarkTheme())
            val uiStyle = remember { ThemePrefs.loadUiStyle(this) }
            AppTheme(darkTheme = isDarkTheme) {
                CampusNetworkScreen(
                    networkManager = networkManager,
                    portalClient = portalClient,
                    isDarkTheme = isDarkTheme,
                    uiStyle = uiStyle,
                    onBackClick = { finish() },
                    onOpenWifiSettings = { openWifiSettings() },
                    onRequestPermissions = { permissions ->
                        requestPermissionLauncher.launch(permissions.toTypedArray())
                    }
                )
            }
        }
    }

    private fun openWifiSettings() {
        try {
            val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val fallbackIntent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(fallbackIntent)
            } catch (_: Exception) {
                Toast.makeText(this, "无法打开系统设置，请手动在桌面打开", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
fun CampusNetworkScreen(
    networkManager: CampusNetworkManager,
    portalClient: CampusPortalClient,
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL,
    onBackClick: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onRequestPermissions: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = AppPalette.of(isDarkTheme)
    val prefs = remember { context.getSharedPreferences("campus_network_prefs", Context.MODE_PRIVATE) }

    var username by remember { mutableStateOf(prefs.getString("username", "") ?: "") }
    var password by remember { mutableStateOf(prefs.getString("password", "") ?: "") }
    var passwordVisible by remember { mutableStateOf(false) }

    var statusTitle by remember { mutableStateOf("正在检测网络...") }
    var statusSubtitle by remember { mutableStateOf("请稍候") }
    var statusColor by remember { mutableStateOf(Color(0xFF64748B)) }

    var isConnectedAndAuthenticated by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var isLoggingIn by remember { mutableStateOf(false) }

    var showPermissionDialog by remember { mutableStateOf(false) }
    var missingPermissionsList by remember { mutableStateOf<List<String>>(emptyList()) }
    var showLocationDialog by remember { mutableStateOf(false) }

    var isCurrentlyOnMasuWifi by remember { mutableStateOf(false) }
    var webViewReloadTrigger by remember { mutableStateOf(0) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var isWebViewRefreshing by remember { mutableStateOf(false) }
    var lastConnectionState by remember { mutableStateOf(false) }

    val latestIsOnMasuWifi by rememberUpdatedState(isCurrentlyOnMasuWifi)
    val latestIsDarkTheme by rememberUpdatedState(isDarkTheme)

    val portalUrl = CampusPortalClient.PRIMARY_PORTAL_URL

    fun checkAndAutoLogin(isManualRefresh: Boolean = false) {
        if (isChecking) return
        isChecking = true

        if (!isManualRefresh && statusTitle == "正在检测网络...") {
            statusTitle = "正在检测网络..."
            statusSubtitle = "请稍候"
            statusColor = Color(0xFF64748B)
        }

        scope.launch {
            when (val wifiState = networkManager.checkWifiState("MASU")) {
                is WifiCheckResult.Connected -> {
                    isCurrentlyOnMasuWifi = true
                    val ssidName = wifiState.ssid
                    if (!isManualRefresh) {
                        statusTitle = "已连入 $ssidName"
                        statusSubtitle = "正在检测 Portal 认证状态..."
                        statusColor = Color(0xFFF59E0B)
                    }

                    when (val portalState = portalClient.checkPortalState()) {
                        is PortalState.Authenticated -> {
                            statusTitle = "校园网已连接 ($ssidName)"
                            statusColor = Color(0xFF10B981)
                            statusSubtitle = "认证成功，可畅享高速网络"
                            isConnectedAndAuthenticated = true
                        }
                        is PortalState.LoginRequired -> {
                            statusTitle = "已连入 $ssidName（待认证）"
                            statusColor = Color(0xFFF59E0B)
                            isConnectedAndAuthenticated = false

                            if (username.isNotBlank() && password.isNotBlank()) {
                                statusSubtitle = "检测到已保存凭据，正在后台自动认证..."
                                isLoggingIn = true
                                when (val loginRes = portalClient.performLogin(username, password)) {
                                    is AuthResult.Success -> {
                                        statusTitle = "校园网已连接 ($ssidName)"
                                        statusSubtitle = "后台自动认证成功！"
                                        statusColor = Color(0xFF10B981)
                                        isConnectedAndAuthenticated = true
                                    }
                                    is AuthResult.Failed -> {
                                        statusSubtitle = "自动登录失败: ${loginRes.message}"
                                        statusColor = Color(0xFFE53935)
                                    }
                                }
                                isLoggingIn = false
                            } else {
                                statusSubtitle = "请输入学号密码完成认证"
                            }
                        }
                        is PortalState.Unreachable -> {
                            statusTitle = "MASU 网关不可达"
                            statusSubtitle = "当前网络未分配有效网关，请尝试切换 5G/2.4G 频段"
                            statusColor = Color(0xFFE53935)
                            isConnectedAndAuthenticated = false
                        }
                        is PortalState.Unknown -> {
                            statusTitle = "网络状态未知"
                            statusSubtitle = portalState.message
                            statusColor = Color(0xFFF59E0B)
                            isConnectedAndAuthenticated = false
                        }
                    }
                }
                is WifiCheckResult.NotConnectedToTarget -> {
                    isCurrentlyOnMasuWifi = false
                    val otherSsid = wifiState.currentSsid
                    statusTitle = "未连接 MASU"
                    statusSubtitle = "当前在 [$otherSsid]，点击一键登录将自动跳转连接 MASU"
                    statusColor = Color(0xFFE53935)
                    isConnectedAndAuthenticated = false
                }
                is WifiCheckResult.NoWifiConnected -> {
                    isCurrentlyOnMasuWifi = false
                    statusTitle = "未连接 Wi-Fi"
                    statusSubtitle = "点击一键登录将跳转打开 WLAN 设置\n建议在设置中启用设备 Mac 地址"
                    statusColor = Color(0xFFE53935)
                    isConnectedAndAuthenticated = false
                }
                is WifiCheckResult.PermissionDenied -> {
                    isCurrentlyOnMasuWifi = false
                    statusTitle = "缺少定位权限"
                    statusSubtitle = "点击授予权限以识别当前校园网"
                    statusColor = Color(0xFFE53935)
                    missingPermissionsList = wifiState.missingPermissions
                    showPermissionDialog = true
                    isConnectedAndAuthenticated = false
                }
                is WifiCheckResult.LocationDisabled -> {
                    isCurrentlyOnMasuWifi = false
                    statusTitle = "系统定位未开启"
                    statusSubtitle = "Android 系统要求开启定位才能获取 Wi-Fi 名称"
                    statusColor = Color(0xFFE53935)
                    showLocationDialog = true
                    isConnectedAndAuthenticated = false
                }
            }

            if (isConnectedAndAuthenticated != lastConnectionState) {
                lastConnectionState = isConnectedAndAuthenticated
                webViewReloadTrigger++
            }

            isChecking = false
        }
    }

    fun handleOneClickLogin() {
        scope.launch {
            when (val wifiState = networkManager.checkWifiState("MASU")) {
                is WifiCheckResult.Connected -> {
                    if (username.isBlank() || password.isBlank()) {
                        Toast.makeText(context, "请先输入学号和密码", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    isLoggingIn = true
                    when (val result = portalClient.performLogin(username, password)) {
                        is AuthResult.Success -> {
                            Toast.makeText(context, "MASU 认证成功！", Toast.LENGTH_SHORT).show()
                            checkAndAutoLogin(true)
                            webViewReloadTrigger++
                        }
                        is AuthResult.Failed -> {
                            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                        }
                    }
                    isLoggingIn = false
                }
                is WifiCheckResult.PermissionDenied -> {
                    missingPermissionsList = wifiState.missingPermissions
                    showPermissionDialog = true
                }
                is WifiCheckResult.LocationDisabled -> {
                    showLocationDialog = true
                }
                else -> {
                    Toast.makeText(context, "正在为您跳转到系统 WLAN 设置连接 MASU...", Toast.LENGTH_SHORT).show()
                    onOpenWifiSettings()
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkAndAutoLogin(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // 复用同一个 WebView 实例刷新，不再使用 key() 反复重建销毁造成开销与泄漏
    LaunchedEffect(webViewReloadTrigger) {
        if (webViewReloadTrigger > 0) {
            isWebViewRefreshing = true
            webViewInstance?.loadUrl(portalUrl)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewInstance?.stopLoading()
            webViewInstance?.destroy()
            webViewInstance = null
        }
    }

    Scaffold(
        containerColor = palette.containerBg,
        topBar = {
            MasuTopBar(
                title = "校园网连接助手",
                subtitle = "MASU 认证与网关状态检测",
                isDarkTheme = isDarkTheme,
                onBackClick = onBackClick,
                actions = {
                    IconButton(onClick = onOpenWifiSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "WLAN 设置",
                            tint = palette.titleText
                        )
                    }
                    IconButton(
                        onClick = {
                            checkAndAutoLogin(true)
                            webViewReloadTrigger++
                        },
                        enabled = !isChecking && !isLoggingIn
                    ) {
                        RotatingRefreshIcon(
                            isSpinning = isChecking,
                            contentDescription = "刷新",
                            tint = palette.titleText,
                            durationMs = 800
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 状态卡片
            Card(
                colors = CardDefaults.cardColors(containerColor = statusColor),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .background(Color.White, shape = CircleShape)
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = statusColor
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusTitle,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = statusSubtitle,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }

                    if (!isConnectedAndAuthenticated) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onOpenWifiSettings,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("连接MASU", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }

            // 登录表单卡片
            MasuCard(
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            prefs.edit().putString("username", it).apply()
                        },
                        label = { Text("学号") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            prefs.edit().putString("password", it).apply()
                        },
                        label = { Text("密码") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (passwordVisible) "隐藏密码" else "显示密码"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { handleOneClickLogin() },
                        enabled = !isLoggingIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isLoggingIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在向 MASU 后台提交认证...")
                        } else {
                            Text("⚡ 一键连接并认证登录", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 内嵌网页 WebView 卡片
            MasuCard(
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = palette.elevatedBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        if (webViewInstance?.canGoBack() == true) {
                                            webViewInstance?.goBack()
                                        } else {
                                            Toast.makeText(context, "已经是第一页了", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("◀ 上一页", fontSize = 11.sp, color = palette.titleText)
                                }

                                IconButton(
                                    onClick = { webViewReloadTrigger++ },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    RotatingRefreshIcon(
                                        isSpinning = isWebViewRefreshing,
                                        contentDescription = "刷新网页",
                                        tint = palette.accentBlue,
                                        durationMs = 600,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                TextButton(
                                    onClick = {
                                        try {
                                            val currentUrl = webViewInstance?.url ?: portalUrl
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl))
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "无法唤起外部浏览器", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("🌐 浏览器打开", fontSize = 11.sp, color = palette.titleText)
                                }
                            }

                            Text(
                                "双指缩放",
                                fontSize = 10.sp,
                                color = palette.descText,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    setSupportZoom(true)
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        isWebViewRefreshing = false
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        isWebViewRefreshing = false
                                        if (request?.isForMainFrame == true) {
                                            val bgColor = if (latestIsDarkTheme) "#121212" else "#EEF2F8"
                                            val textColor = if (latestIsDarkTheme) "#ffffff" else "#2D3748"
                                            val descColor = if (latestIsDarkTheme) "#aaaaaa" else "#718096"

                                            if (latestIsOnMasuWifi) {
                                                view?.loadDataWithBaseURL(
                                                    null,
                                                    "<html><body style='text-align:center;padding-top:50px;font-family:sans-serif;background-color:$bgColor;color:$textColor;'>" +
                                                            "<h3>🎉 校园网当前已处于联网状态</h3>" +
                                                            "<p style='color:$descColor;font-size:14px;'>网关已停止响应登录页（属正常现象）。</p>" +
                                                            "<br><a href='https://www.baidu.com' style='color:#4CAF50;font-size:16px;text-decoration:none;'>点击这里访问外网测试网页 &gt;&gt;</a>" +
                                                            "</body></html>",
                                                    "text/html",
                                                    "UTF-8",
                                                    null
                                                )
                                            } else {
                                                view?.loadDataWithBaseURL(
                                                    null,
                                                    "<html><body style='text-align:center;padding-top:50px;font-family:sans-serif;background-color:$bgColor;color:$textColor;'>" +
                                                            "<h3 style='color:#E53935;'>⚠️ 当前未连入 MASU 校园网</h3>" +
                                                            "<p style='color:$descColor;font-size:14px;'>请先连接 MASU Wi-Fi 才能进行校园网认证。</p>" +
                                                            "</body></html>",
                                                    "text/html",
                                                    "UTF-8",
                                                    null
                                                )
                                            }
                                        }
                                    }
                                }

                                loadUrl(portalUrl)
                                webViewInstance = this
                            }
                        },
                        update = { webView ->
                            webViewInstance = webView
                        }
                    )
                }
            }
        }
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text("需要定位权限", fontWeight = FontWeight.Bold) },
            text = { Text("Android 系统规定，获取当前连接的 Wi-Fi 名称（SSID）必须拥有精确定位权限。本应用仅用于识别校园网，绝不收集您的地理位置。") },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionDialog = false
                    onRequestPermissions(missingPermissionsList)
                }) {
                    Text("去授权")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showLocationDialog) {
        AlertDialog(
            onDismissRequest = { showLocationDialog = false },
            title = { Text("系统定位开关未开启", fontWeight = FontWeight.Bold) },
            text = { Text("检测到您的手机系统定位服务已关闭，无法读取当前的 Wi-Fi。请前往系统设置开启定位服务。") },
            confirmButton = {
                TextButton(onClick = {
                    showLocationDialog = false
                    try {
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    } catch (_: Exception) {
                        onOpenWifiSettings()
                    }
                }) {
                    Text("去开启定位")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun RotatingRefreshIcon(
    isSpinning: Boolean,
    contentDescription: String,
    tint: Color,
    durationMs: Int,
    modifier: Modifier = Modifier
) {
    val rotation = if (isSpinning) {
        val transition = rememberInfiniteTransition(label = "spin_refresh")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "spin_angle"
        )
        anim
    } else {
        0f
    }

    Icon(
        imageVector = Icons.Default.Refresh,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.rotate(rotation)
    )
}
