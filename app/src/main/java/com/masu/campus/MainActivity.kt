package com.masu.campus

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.masu.campus.ui.components.LiquidSegmentedTabBar
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.centerFocusScale
import com.masu.campus.ui.components.decodeSampledAvatarBitmap
import com.masu.campus.ui.components.fetchRemoteVersionInfo
import com.masu.campus.ui.components.longHoldDraggable
import com.masu.campus.ui.components.magneticPress
import com.masu.campus.ui.components.neumorphicSurface
import com.masu.campus.ui.components.rememberCollisionOffset
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.AppUiStyle
import com.masu.campus.ui.theme.ThemePrefs
import com.tencent.mm.opensdk.modelbiz.WXLaunchMiniProgram
import com.tencent.mm.opensdk.openapi.WXAPIFactory
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val KEY_HOME_SHORTCUT_ORDER = "home_shortcut_order"

private val DEFAULT_HOME_SHORTCUTS = listOf(
    ShortcutItemModel("campus_card", "校园卡", "卡充值 / 查余额"),
    ShortcutItemModel("unified_scan", "快捷扫码", "微信 / 支付宝扫一扫"),
    ShortcutItemModel("campus_network", "校园网", "MASU 一键认证登录"),
    ShortcutItemModel("campus_apps", "校园应用", "学习通 / 今日校园等"),
    ShortcutItemModel("express_pickup", "快递取件", "菜鸟 / 淘宝 / 拼多多\n身份码、取件码"),
    ShortcutItemModel("campus_map", "校园地图", "实时定位导航"),
    ShortcutItemModel("course_schedule", "课表日程", "周课表与随手待办"),
    ShortcutItemModel("bike", "小嘚出行", "共享单车快捷开锁")
)

private fun loadSavedHomeShortcuts(context: Context): List<ShortcutItemModel> {
    val prefs = context.getSharedPreferences("masu_user_prefs", Context.MODE_PRIVATE)
    val saved = prefs.getString(KEY_HOME_SHORTCUT_ORDER, null)
    if (saved.isNullOrBlank()) return DEFAULT_HOME_SHORTCUTS
    val byId = DEFAULT_HOME_SHORTCUTS.associateBy { it.id }
    val ordered = saved.split(",").mapNotNull { byId[it.trim()] }.toMutableList()
    DEFAULT_HOME_SHORTCUTS.forEach { item ->
        if (ordered.none { it.id == item.id }) {
            ordered.add(item)
        }
    }
    return ordered
}

private fun saveHomeShortcutOrder(context: Context, list: List<ShortcutItemModel>) {
    context.getSharedPreferences("masu_user_prefs", Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_HOME_SHORTCUT_ORDER, list.joinToString(",") { it.id })
        .apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val systemDark = isSystemInDarkTheme()
            var isDarkTheme by remember { mutableStateOf(ThemePrefs.load(this, systemDark)) }
            var uiStyle by remember { mutableStateOf(ThemePrefs.loadUiStyle(this)) }

            AppTheme(darkTheme = isDarkTheme) {
                MainRootScreen(
                    isDarkTheme = isDarkTheme,
                    uiStyle = uiStyle,
                    onThemeChanged = { newDark ->
                        isDarkTheme = newDark
                        ThemePrefs.save(this, newDark)
                    },
                    onStyleChanged = { newStyle ->
                        uiStyle = newStyle
                        ThemePrefs.saveUiStyle(this, newStyle)
                    }
                )
            }
        }
    }
}

// 获取本地 App 的版本名称和版本号
fun getAppVersionInfo(context: Context): Pair<String, Int> {
    return try {
        val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val versionName = pInfo.versionName ?: "1.0"
        val versionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            pInfo.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            pInfo.versionCode
        }
        Pair(versionName, versionCode)
    } catch (_: Exception) {
        Pair("1.0", 1)
    }
}

/**
 * 专属浏览器唤起方法：通过指定 text/html 类型，过滤掉非浏览器应用，只罗列主流浏览器
 */
fun openUrlWithSystemChooser(context: Context, urlString: String) {
    try {
        val uri = Uri.parse(urlString)
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            setDataAndType(uri, "text/html")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val targetIntent = if (context.packageManager.queryIntentActivities(intent, 0).isNotEmpty()) {
            intent
        } else {
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val chooser = Intent.createChooser(targetIntent, "选择浏览器打开")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (_: Exception) {
        Toast.makeText(context, "未找到可用的浏览器应用", Toast.LENGTH_SHORT).show()
    }
}

/**
 * 唤起“小嘚出行”微信小程序
 * 当前临时修改：保留原有小程序拉起代码，默认复制名称并直接打开微信首页
 */
fun openMiniProgram(context: Context) {
    try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("MiniProgramName", "小嘚出行"))
    } catch (_: Exception) {
    }

    val intent = context.packageManager.getLaunchIntentForPackage("com.tencent.mm")
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        Toast.makeText(context, "已复制“小嘚出行”，进入微信下拉搜索即可", Toast.LENGTH_SHORT).show()
    } else {
        Toast.makeText(context, "未检测到微信，请先安装微信", Toast.LENGTH_SHORT).show()
    }

    /* 
     * 【原底层小程序拉起代码（已保留，待后台权限通过后解除注释即可）】
     * val appId = "wx825eebb35087d0e2" 
     * val api = WXAPIFactory.createWXAPI(context, appId)
     * api.registerApp(appId)
     *
     * val req = WXLaunchMiniProgram.Req().apply {
     *     userName = "gh_c43f3d950fb3" 
     *     path = "" 
     *     miniprogramType = WXLaunchMiniProgram.Req.MINIPTOGRAM_TYPE_RELEASE 
     * }
     * api.sendReq(req)
     */
}

@Composable
fun MainRootScreen(
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle,
    onThemeChanged: (Boolean) -> Unit,
    onStyleChanged: (AppUiStyle) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    var isOpen by remember { mutableStateOf(false) }
    var isHomeOrderEditMode by remember { mutableStateOf(false) }
    var showAnnouncement by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val (_, localVersionCode) = remember { getAppVersionInfo(context) }
    val palette = AppPalette.of(isDarkTheme)
    val scope = rememberCoroutineScope()

    val homeShortcuts = remember {
        mutableStateListOf<ShortcutItemModel>().apply {
            addAll(loadSavedHomeShortcuts(context))
        }
    }

    // 返回键优先关闭侧边栏或退出首页排版模式，而不是直接退出 App
    BackHandler(enabled = isOpen || isHomeOrderEditMode) {
        if (isOpen) {
            isOpen = false
        } else if (isHomeOrderEditMode) {
            saveHomeShortcutOrder(context, homeShortcuts.toList())
            isHomeOrderEditMode = false
        }
    }

    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val drawerWidthDp = minOf(configuration.screenWidthDp.dp * 0.56f, 248.dp)
    val drawerWidthPx = with(density) { drawerWidthDp.toPx() }.coerceAtLeast(1f)
    val edgeThresholdPx = with(density) { 36.dp.toPx() }

    val drawerProgress = remember { Animatable(0f) }
    var dragVelocityFactor by remember { mutableStateOf(0f) }

    LaunchedEffect(isOpen) {
        drawerProgress.animateTo(
            targetValue = if (isOpen) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f)
        )
        dragVelocityFactor = 0f
    }

    val progress = drawerProgress.value.coerceIn(0f, 1f)

    ForceUpdateChecker(currentVersionCode = localVersionCode, isDarkTheme = isDarkTheme)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                val velocityTracker = VelocityTracker()
                var tracking = false
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        velocityTracker.resetTracking()
                        tracking = (drawerProgress.value > 0.05f) || (startOffset.x <= edgeThresholdPx)
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        if (!tracking) return@detectHorizontalDragGestures
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val vx = velocityTracker.calculateVelocity().x
                        dragVelocityFactor = (vx / 18000f).coerceIn(-0.04f, 0.04f)
                        val next = (drawerProgress.value + dragAmount / drawerWidthPx).coerceIn(0f, 1f)
                        scope.launch {
                            drawerProgress.snapTo(next)
                        }
                    },
                    onDragEnd = {
                        if (!tracking) return@detectHorizontalDragGestures
                        val vx = velocityTracker.calculateVelocity().x
                        val shouldOpen = when {
                            vx > 450f -> true
                            vx < -450f -> false
                            else -> drawerProgress.value > 0.38f
                        }
                        dragVelocityFactor = 0f
                        isOpen = shouldOpen
                        scope.launch {
                            drawerProgress.animateTo(
                                targetValue = if (shouldOpen) 1f else 0f,
                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f)
                            )
                        }
                        tracking = false
                    },
                    onDragCancel = {
                        tracking = false
                        dragVelocityFactor = 0f
                        scope.launch {
                            drawerProgress.animateTo(
                                targetValue = if (isOpen) 1f else 0f,
                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f)
                            )
                        }
                    }
                )
            }
    ) {
        Scaffold(
            containerColor = palette.containerBg,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shiftPx = drawerWidthPx * 0.24f * progress
                    translationX = shiftPx
                    val contentScale = 1f - 0.035f * progress
                    scaleX = contentScale
                    scaleY = contentScale
                },
            bottomBar = {
                LiquidBottomNavBar(
                    selectedTab = selectedTab,
                    isDarkTheme = isDarkTheme,
                    uiStyle = uiStyle,
                    onSelectTab = { tab ->
                        selectedTab = tab
                        if (tab != 0) isHomeOrderEditMode = false
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> HomeScreen(
                        isDarkTheme = isDarkTheme,
                        uiStyle = uiStyle,
                        progress = progress,
                        shortcuts = homeShortcuts,
                        isEditOrderMode = isHomeOrderEditMode,
                        onOpenChange = { isOpen = it },
                        onThemeToggle = { onThemeChanged(!isDarkTheme) },
                        onMoveShortcut = { fromIndex, toIndex ->
                            if (fromIndex in homeShortcuts.indices && toIndex in homeShortcuts.indices && fromIndex != toIndex) {
                                val moved = homeShortcuts.removeAt(fromIndex)
                                homeShortcuts.add(toIndex, moved)
                            }
                        },
                        onPersistOrder = {
                            saveHomeShortcutOrder(context, homeShortcuts.toList())
                        },
                        onResetDefaultOrder = {
                            homeShortcuts.clear()
                            homeShortcuts.addAll(DEFAULT_HOME_SHORTCUTS)
                            saveHomeShortcutOrder(context, homeShortcuts.toList())
                            Toast.makeText(context, "已恢复默认排序", Toast.LENGTH_SHORT).show()
                        },
                        onEditModeChange = { isHomeOrderEditMode = it },
                        onNavigateToSchedule = { selectedTab = 1 }
                    )
                    1 -> ScheduleScreen(
                        isDarkTheme = isDarkTheme,
                        uiStyle = uiStyle,
                        showBackButton = false
                    )
                    2 -> ProfileScreen(
                        isDarkTheme = isDarkTheme,
                        uiStyle = uiStyle,
                        onThemeChanged = onThemeChanged,
                        onStyleChanged = onStyleChanged
                    )
                }
            }
        }

        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f * progress))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { isOpen = false }
            )

            AppDrawer(
                progress = progress,
                dragVelocityFactor = dragVelocityFactor,
                onDismiss = { isOpen = false },
                context = context,
                isDarkTheme = isDarkTheme,
                onNavigateTab = { tabIndex ->
                    selectedTab = tabIndex
                    isOpen = false
                    if (tabIndex != 0) isHomeOrderEditMode = false
                },
                onOpenAnnouncement = { showAnnouncement = true },
                onOpenHomeOrderEditor = {
                    selectedTab = 0
                    isHomeOrderEditMode = true
                }
            )
        }
    }

    if (showAnnouncement) {
        AppAnnouncementDialog(
            isDarkTheme = isDarkTheme,
            isForced = false,
            onDismiss = { showAnnouncement = false },
            onConfirm = { showAnnouncement = false },
            onFaqClick = {
                showAnnouncement = false
                try {
                    val intent = Intent(context, FaqActivity::class.java).apply {
                        putExtra("isDarkTheme", isDarkTheme)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "无法打开常见问题页面", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

/**
 * 5. Liquid Tab Indicator（底部导航栏）
 */
@Composable
fun LiquidBottomNavBar(
    selectedTab: Int,
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle,
    onSelectTab: (Int) -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)
    val navItems = remember {
        listOf(
            "首页" to Icons.Default.Home,
            "课表日程" to Icons.Default.DateRange,
            "我的" to Icons.Default.Person
        )
    }

    val startFraction = remember { Animatable(selectedTab.toFloat()) }
    val endFraction = remember { Animatable((selectedTab + 1).toFloat()) }
    var previousTab by remember { mutableStateOf(selectedTab) }

    LaunchedEffect(selectedTab) {
        val movingRight = selectedTab >= previousTab
        previousTab = selectedTab
        val targetStart = selectedTab.toFloat()
        val targetEnd = (selectedTab + 1).toFloat()

        if (movingRight) {
            launch { endFraction.animateTo(targetEnd, spring(dampingRatio = 0.62f, stiffness = 500f)) }
            launch { startFraction.animateTo(targetStart, spring(dampingRatio = 0.72f, stiffness = 260f)) }
        } else {
            launch { startFraction.animateTo(targetStart, spring(dampingRatio = 0.62f, stiffness = 500f)) }
            launch { endFraction.animateTo(targetEnd, spring(dampingRatio = 0.72f, stiffness = 260f)) }
        }
    }

    Surface(
        color = palette.navBarBg,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (isDarkTheme) 0.dp else if (uiStyle == AppUiStyle.MINIMAL) 8.dp else 10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            val slotWidth = maxWidth / navItems.size
            val leftDp = slotWidth * startFraction.value
            val pillWidthDp = (slotWidth * (endFraction.value - startFraction.value)).coerceAtLeast(slotWidth * 0.45f)

            Box(
                modifier = Modifier
                    .offset(x = leftDp)
                    .width(pillWidthDp)
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.accentBlue.copy(alpha = if (isDarkTheme) 0.22f else 0.14f))
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                navItems.forEachIndexed { index, (label, icon) ->
                    val selected = index == selectedTab
                    val itemColor = if (selected) palette.accentBlue else palette.descText

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .centerFocusScale(isFocused = selected, focusedScale = 1.05f, unfocusedScale = 0.96f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { onSelectTab(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = itemColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = itemColor
                        )
                    }
                }
            }
        }
    }
}

/**
 * 全局启动强更检查组件
 */
@Composable
fun ForceUpdateChecker(currentVersionCode: Int, isDarkTheme: Boolean) {
    var showForceUpdateDialog by remember { mutableStateOf(false) }
    var updateDescription by remember { mutableStateOf("") }
    var updateDownloadUrl by remember { mutableStateOf("") }
    var serverIsForce by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        val info = fetchRemoteVersionInfo() ?: return@LaunchedEffect
        if (info.latestVersionCode > currentVersionCode) {
            updateDescription = info.desc
            updateDownloadUrl = info.downloadUrl
            // 低于最低兼容版本号时强更，否则按 isForce 决定
            serverIsForce = info.isForce || (currentVersionCode < info.minSupportedVersionCode)
            showForceUpdateDialog = true
        }
    }

    if (showForceUpdateDialog) {
        AppAnnouncementDialog(
            isDarkTheme = isDarkTheme,
            isForced = serverIsForce,
            customContent = updateDescription.ifBlank { null },
            onDismiss = {
                if (!serverIsForce) {
                    showForceUpdateDialog = false
                }
            },
            onConfirm = {
                if (!serverIsForce) {
                    showForceUpdateDialog = false
                }
                if (updateDownloadUrl.isNotBlank()) {
                    openUrlWithSystemChooser(context, updateDownloadUrl)
                }
            }
        )
    }
}

/**
 * 公共公告弹窗组件
 */
@Composable
fun AppAnnouncementDialog(
    isDarkTheme: Boolean,
    isForced: Boolean,
    customContent: String? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onFaqClick: (() -> Unit)? = null
) {
    val palette = AppPalette.of(isDarkTheme)
    val defaultDesc = "【v1.1.1 更新内容】\n" +
        "• 新增底部「课表日程」独立板块：二维课程表与日程待办合二为一\n" +
        "• 新增马院教务系统一键导课（内置浏览器直登、自动识别当前周与马院标准作息），并支持 CSV/JSON 导入导出\n" +
        "• 新增课表设置：默认隐藏非本周课程，可自由切换显示非本周、显示周末、当前周次与自定义作息时间\n" +
        "• 校园卡板块新增「一键打开易校园」，原微信校付宝链接保留为备用\n" +
        "• 修复淘宝身份码偶尔提示「请使用专属验证码」的问题（直达校园驿站页）\n" +
        "• 首页新增「教务系统」快捷入口；首页入口、日程与待办均支持长按 0.8 秒直接拖动排序\n" +
        "• 全新双风格主题（「极简」浅色新拟态 /「经典」图标徽章 + 右上深浅切换），融入磁吸、液态指示器等 8 种交互动效\n" +
        "• 个人中心上传头像支持圆形框选与双指缩放裁剪\n" +
        "• 新增按最低兼容版本控制更新机制，修复多项内存与渲染细节问题\n\n" +
        "【其它注意事项】\n" +
        "1. 请确保授予应用必要的网络及定位权限。\n" +
        "2. 推荐使用「易校园」使用校园卡服务；教务导课仅在本地完成，不保存密码。\n" +
        "3. 由于未获取相关权限，小嘚出行目前仍不支持一键直达小程序。\n" +
        "4. 如遇使用问题可前往个人中心查看常见问题。"

    AlertDialog(
        onDismissRequest = {
            if (!isForced) onDismiss()
        },
        title = {
            Text(
                text = if (isForced) "📢 MASU Box 版本强制更新" else "📢 MASU Box 最新公告",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (isForced) {
                    Text(
                        text = "检测到重要版本更新，为了保证各项校园服务的正常运行，请立即完成升级覆盖。",
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = customContent ?: defaultDesc,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = palette.secondaryText
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = if (isForced) "立即更新覆盖" else "知道了",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = if (!isForced && onFaqClick != null) {
            {
                TextButton(onClick = onFaqClick) {
                    Text("常见问题")
                }
            }
        } else {
            null
        }
    )
}

private data class ShortcutVisual(
    val icon: ImageVector,
    val accentColor: Color
)

private fun visualForShortcut(id: String): ShortcutVisual = when (id) {
    "express_pickup" -> ShortcutVisual(Icons.Default.LocalShipping, Color(0xFFF97316))
    "campus_map" -> ShortcutVisual(Icons.Default.Map, Color(0xFF14B8A6))
    "campus_network" -> ShortcutVisual(Icons.Default.Wifi, Color(0xFF8B5CF6))
    "unified_scan" -> ShortcutVisual(Icons.Default.QrCodeScanner, Color(0xFF3B82F6))
    "campus_apps" -> ShortcutVisual(Icons.Default.Apps, Color(0xFF0EA5E9))
    "campus_card" -> ShortcutVisual(Icons.Default.CreditCard, Color(0xFF10B981))
    "course_schedule" -> ShortcutVisual(Icons.Default.EventNote, Color(0xFF6366F1))
    "bike" -> ShortcutVisual(Icons.Default.DirectionsBike, Color(0xFFF59E0B))
    else -> ShortcutVisual(Icons.Default.Apps, Color(0xFF3B82F6))
}

@Composable
fun HomeScreen(
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle,
    progress: Float,
    shortcuts: List<ShortcutItemModel>,
    isEditOrderMode: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onThemeToggle: () -> Unit,
    onMoveShortcut: (fromIndex: Int, toIndex: Int) -> Unit,
    onPersistOrder: () -> Unit,
    onResetDefaultOrder: () -> Unit,
    onEditModeChange: (Boolean) -> Unit,
    onNavigateToSchedule: () -> Unit
) {
    val context = LocalContext.current
    val palette = AppPalette.of(isDarkTheme)
    val density = LocalDensity.current
    var showScanDialog by remember { mutableStateOf(false) }
    var pressedGridIndex by remember { mutableStateOf<Int?>(null) }

    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var lastDragEndAt by remember { mutableLongStateOf(0L) }

    val latestShortcuts by rememberUpdatedState(shortcuts)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.containerBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            val headerAlpha = 1f - progress
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp)
                    .graphicsLayer { alpha = headerAlpha },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiStyle == AppUiStyle.CLASSIC) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .magneticPress(maxPullDp = 2.5f)
                                .clip(CircleShape)
                                .background(palette.cardBg)
                                .clickable(enabled = headerAlpha > 0.1f) { onOpenChange(true) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "打开菜单",
                                tint = palette.titleText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = "马院汇",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.titleText,
                        modifier = Modifier
                            .magneticPress(maxPullDp = 2f)
                            .clickable(
                                enabled = headerAlpha > 0.1f,
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { onOpenChange(true) }
                    )
                }

                // 经典模式右上角保留深浅色快速切换按钮
                if (uiStyle == AppUiStyle.CLASSIC) {
                    IconButton(
                        onClick = onThemeToggle,
                        modifier = Modifier
                            .size(38.dp)
                            .magneticPress(maxPullDp = 2.5f)
                            .clip(CircleShape)
                            .background(palette.cardBg)
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "切换深浅模式",
                            tint = palette.titleText,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // 侧边栏「首页排版」激活后的顶部轻提示条（直接拖动任意卡片，无需等待 1.5 秒）
            AnimatedVisibility(
                visible = isEditOrderMode,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.accentBlue.copy(alpha = if (isDarkTheme) 0.22f else 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "按住拖动卡片即可自由排序",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.accentBlue
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "恢复默认",
                                fontSize = 12.sp,
                                color = palette.secondaryText,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onResetDefaultOrder() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            Text(
                                text = "完成",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentBlue,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        onPersistOrder()
                                        onEditModeChange(false)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState(), enabled = draggingId == null)
                    .padding(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 顶部通栏主卡：教务系统
                FeaturedAcademicCard(
                    isDarkTheme = isDarkTheme,
                    uiStyle = uiStyle
                ) {
                    if (!isEditOrderMode) {
                        openAcademicSystem(context)
                    }
                }

                // 2 × 4 自由拖动网格：任意卡片长按 1.5 秒直接浮起拖动换位（无进度条）
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val spacingDp = 14.dp
                    val cardHeightDp = 112.dp
                    val cardWidthDp = (maxWidth - spacingDp) / 2
                    val rows = ((shortcuts.size + 1) / 2).coerceAtLeast(1)
                    val totalHeightDp = cardHeightDp * rows + spacingDp * (rows - 1)

                    val stepXPx = with(density) { (cardWidthDp + spacingDp).toPx() }
                    val stepYPx = with(density) { (cardHeightDp + spacingDp).toPx() }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(totalHeightDp)
                    ) {
                        shortcuts.forEach { item ->
                            key(item.id) {
                                val index = shortcuts.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                val col = index % 2
                                val row = index / 2
                                val isDragging = draggingId == item.id

                                val targetX = col * stepXPx
                                val targetY = row * stepYPx

                                val animatedX by animateFloatAsState(
                                    targetValue = targetX,
                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                                    label = "grid_x_${item.id}"
                                )
                                val animatedY by animateFloatAsState(
                                    targetValue = targetY,
                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                                    label = "grid_y_${item.id}"
                                )
                                val dragScale by animateFloatAsState(
                                    targetValue = if (isDragging) 1.05f else 1f,
                                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                                    label = "grid_scale_${item.id}"
                                )

                                val collisionOffset = rememberCollisionOffset(
                                    itemIndex = index,
                                    pressedIndex = if (draggingId == null) pressedGridIndex else null,
                                    columns = 2
                                )

                                val baseX = (if (isDragging) targetX else animatedX) + collisionOffset.x
                                val baseY = (if (isDragging) targetY else animatedY) + collisionOffset.y

                                // longHoldDraggable 置于 graphicsLayer 平移之前，避免拖动时坐标系回弹抖动
                                Box(
                                    modifier = Modifier
                                        .width(cardWidthDp)
                                        .height(cardHeightDp)
                                        .zIndex(if (isDragging) 10f else 0f)
                                        .offset { IntOffset(baseX.roundToInt(), baseY.roundToInt()) }
                                        .longHoldDraggable(
                                            key = item.id,
                                            holdDurationMs = 800L,
                                            immediateMode = isEditOrderMode,
                                            onDragStart = {
                                                draggingId = item.id
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                pressedGridIndex = null
                                            },
                                            onDrag = { dx, dy ->
                                                dragOffsetX += dx
                                                dragOffsetY += dy
                                                val curIdx = latestShortcuts.indexOfFirst { it.id == item.id }
                                                if (curIdx != -1) {
                                                    val curCol = curIdx % 2
                                                    val curRow = curIdx / 2
                                                    val targetCol = ((curCol * stepXPx + dragOffsetX + stepXPx * 0.5f) / stepXPx)
                                                        .toInt()
                                                        .coerceIn(0, 1)
                                                    val targetRow = ((curRow * stepYPx + dragOffsetY + stepYPx * 0.5f) / stepYPx)
                                                        .toInt()
                                                        .coerceIn(0, rows - 1)
                                                    val targetIdx = (targetRow * 2 + targetCol)
                                                        .coerceIn(0, latestShortcuts.lastIndex)
                                                    if (targetIdx != curIdx) {
                                                        onMoveShortcut(curIdx, targetIdx)
                                                        dragOffsetX -= (targetCol - curCol) * stepXPx
                                                        dragOffsetY -= (targetRow - curRow) * stepYPx
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                draggingId = null
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                lastDragEndAt = SystemClock.uptimeMillis()
                                                onPersistOrder()
                                            }
                                        )
                                        .graphicsLayer {
                                            translationX = if (isDragging) dragOffsetX else 0f
                                            translationY = if (isDragging) dragOffsetY else 0f
                                            scaleX = dragScale
                                            scaleY = dragScale
                                        }
                                ) {
                                    ShortcutCard(
                                        item = item,
                                        isDarkTheme = isDarkTheme,
                                        uiStyle = uiStyle,
                                        enableMagnetic = !isDragging,
                                        onPressedChanged = { pressed ->
                                            if (draggingId == null) {
                                                pressedGridIndex = if (pressed) index else if (pressedGridIndex == index) null else pressedGridIndex
                                            }
                                        }
                                    ) {
                                        if (isEditOrderMode || SystemClock.uptimeMillis() - lastDragEndAt < 450L) {
                                            return@ShortcutCard
                                        }
                                        when (item.id) {
                                            "unified_scan" -> showScanDialog = true
                                            "course_schedule" -> onNavigateToSchedule()
                                            else -> handleShortcutClick(context, item.id, isDarkTheme)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showScanDialog) {
            AlertDialog(
                onDismissRequest = { showScanDialog = false },
                title = { Text(text = "选择扫码通道", fontWeight = FontWeight.Bold) },
                text = { Text(text = "请选择您要使用的扫码方式：") },
                confirmButton = {
                    TextButton(onClick = {
                        showScanDialog = false
                        openWeChatScan(context)
                    }) {
                        Text("微信扫码")
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showScanDialog = false
                        openAlipayScan(context)
                    }) {
                        Text("支付宝扫码")
                    }
                }
            )
        }
    }
}

@Composable
fun FeaturedAcademicCard(
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle,
    onClick: () -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)

    if (uiStyle == AppUiStyle.MINIMAL) {
        MasuCard(
            isDarkTheme = isDarkTheme,
            uiStyle = AppUiStyle.MINIMAL,
            modifier = Modifier.fillMaxWidth(),
            onClick = onClick
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "教务系统",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.titleText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "成绩查询 · 个人课表 · 选课安排",
                        fontSize = 12.sp,
                        color = palette.descText
                    )
                }
                Text(
                    text = "直达 ›",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accentBlue
                )
            }
        }
    } else {
        val gradientColors = if (isDarkTheme) {
            listOf(Color(0xFF1D3557), Color(0xFF2B4C7E))
        } else {
            listOf(Color(0xFF2563EB), Color(0xFF3B82F6))
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isDarkTheme) 0.dp else 6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .magneticPress()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(gradientColors))
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = "教务系统",
                                tint = Color.White,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "教务系统",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "成绩查询 · 个人课表 · 选课安排",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "进入",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShortcutCard(
    item: ShortcutItemModel,
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle,
    modifier: Modifier = Modifier,
    enableMagnetic: Boolean = true,
    onPressedChanged: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)
    val visual = remember(item.id) { visualForShortcut(item.id) }

    MasuCard(
        isDarkTheme = isDarkTheme,
        uiStyle = uiStyle,
        enableMagnetic = enableMagnetic,
        modifier = modifier.fillMaxSize(),
        onPressedChanged = onPressedChanged,
        onClick = onClick
    ) {
        if (uiStyle == AppUiStyle.MINIMAL) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = item.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.titleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.description,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = palette.descText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(visual.accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = item.title,
                        tint = visual.accentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = item.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.titleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.description.replace("\n", " · "),
                        fontSize = 11.sp,
                        color = palette.descText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 恢复原版清爽居中的「我的」界面布局，并把「外观主题」升级为可点击展开：
 * 展开后可开关深色模式，并切换「极简 / 经典」两种视觉风格。
 */
@Composable
fun ProfileScreen(
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle,
    onThemeChanged: (Boolean) -> Unit,
    onStyleChanged: (AppUiStyle) -> Unit
) {
    val context = LocalContext.current
    val palette = AppPalette.of(isDarkTheme)

    val sharedPreferences = remember { context.getSharedPreferences("masu_user_prefs", Context.MODE_PRIVATE) }
    val deviceAccount = remember {
        val rawId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN"
        val shortId = rawId.hashCode().toUInt().toString(16).uppercase()
        "MASU_DEV_$shortId"
    }

    var customName by remember { mutableStateOf(sharedPreferences.getString("user_name", deviceAccount) ?: deviceAccount) }
    var avatarUriStr by remember { mutableStateOf(sharedPreferences.getString("user_avatar_uri", "") ?: "") }
    var avatarEmoji by remember { mutableStateOf(sharedPreferences.getString("user_avatar_emoji", "🌲") ?: "🌲") }
    var themeExpanded by remember { mutableStateOf(false) }

    var avatarBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(avatarUriStr) {
        avatarBitmap = decodeSampledAvatarBitmap(context, avatarUriStr, reqSizePx = 256)
    }

    DisposableEffect(Unit) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
            customName = prefs.getString("user_name", deviceAccount) ?: deviceAccount
            avatarUriStr = prefs.getString("user_avatar_uri", "") ?: ""
            avatarEmoji = prefs.getString("user_avatar_emoji", "🌲") ?: "🌲"
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val (versionName, _) = remember { getAppVersionInfo(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.containerBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .magneticPress(maxPullDp = 3f)
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    try {
                        val intent = Intent(context, AccountActivity::class.java).apply {
                            putExtra("isDarkTheme", isDarkTheme)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "无法打开账号详情", Toast.LENGTH_SHORT).show()
                    }
                }
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .neumorphicSurface(
                        isDarkTheme = isDarkTheme,
                        cornerRadius = 36.dp,
                        lightOffset = 3.dp,
                        darkOffset = 4.dp,
                        blurRadius = 7.dp
                    )
                    .clip(CircleShape)
                    .background(palette.accentBlue.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                val decoded = avatarBitmap
                if (decoded != null) {
                    Image(
                        bitmap = decoded.asImageBitmap(),
                        contentDescription = "用户头像",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(text = avatarEmoji, fontSize = 32.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = customName,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = palette.titleText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = deviceAccount,
                fontSize = 12.sp,
                color = palette.descText
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MasuCard(
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle,
                modifier = Modifier.fillMaxWidth(),
                onClick = { themeExpanded = !themeExpanded }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "外观主题",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.titleText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${if (isDarkTheme) "深色模式" else "浅色模式"} · ${uiStyle.label}风格（点击展开）",
                                fontSize = 12.sp,
                                color = palette.descText
                            )
                        }
                        val arrowRotation by animateFloatAsState(
                            targetValue = if (themeExpanded) 90f else 0f,
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = 360f),
                            label = "theme_arrow"
                        )
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "展开主题选项",
                            tint = palette.descText,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = arrowRotation }
                        )
                    }

                    AnimatedVisibility(
                        visible = themeExpanded,
                        enter = fadeIn() + expandVertically(spring(dampingRatio = 0.75f, stiffness = 360f)),
                        exit = fadeOut() + shrinkVertically(spring(stiffness = 400f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(color = palette.divider.copy(alpha = 0.6f), thickness = 0.6.dp)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "深色模式",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.titleText
                                    )
                                    Text(
                                        text = if (isDarkTheme) "已开启深色护眼配色" else "当前为浅色新拟态配色",
                                        fontSize = 11.sp,
                                        color = palette.descText
                                    )
                                }
                                Switch(
                                    checked = isDarkTheme,
                                    onCheckedChange = { onThemeChanged(it) }
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "界面风格",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.titleText
                                )
                                LiquidSegmentedTabBar(
                                    tabs = listOf(AppUiStyle.MINIMAL.label, AppUiStyle.CLASSIC.label),
                                    selectedIndex = if (uiStyle == AppUiStyle.MINIMAL) 0 else 1,
                                    isDarkTheme = isDarkTheme,
                                    onSelect = { idx ->
                                        onStyleChanged(if (idx == 0) AppUiStyle.MINIMAL else AppUiStyle.CLASSIC)
                                    }
                                )
                                Text(
                                    text = uiStyle.subtitle,
                                    fontSize = 11.sp,
                                    color = palette.descText
                                )
                            }
                        }
                    }
                }
            }

            ProfileSimpleCard(
                title = "常见问题与帮助",
                subtitle = "查看使用答疑与说明",
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle
            ) {
                try {
                    val intent = Intent(context, FaqActivity::class.java).apply {
                        putExtra("isDarkTheme", isDarkTheme)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "无法打开常见问题页面", Toast.LENGTH_SHORT).show()
                }
            }

            ProfileSimpleCard(
                title = "App 版本",
                subtitle = "点击查看App版本",
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle
            ) {
                Toast.makeText(context, "当前版本：v$versionName", Toast.LENGTH_SHORT).show()
            }

            ProfileSimpleCard(
                title = "关于软件",
                subtitle = "了解开发者与软件信息",
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle
            ) {
                try {
                    val intent = Intent(context, AboutActivity::class.java).apply {
                        putExtra("isDarkTheme", isDarkTheme)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "无法打开关于页面", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
private fun ProfileSimpleCard(
    title: String,
    subtitle: String,
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle,
    onClick: () -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)
    MasuCard(
        isDarkTheme = isDarkTheme,
        uiStyle = uiStyle,
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = palette.titleText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = palette.descText
            )
        }
    }
}

fun openAcademicSystem(context: Context) {
    openUrlWithSystemChooser(context, "https://jwxt.masu.edu.cn/eams/home.action")
}

fun handleShortcutClick(context: Context, id: String, isDarkTheme: Boolean) {
    when (id) {
        "academic_system" -> openAcademicSystem(context)
        "campus_card" -> openCardActivity(context, isDarkTheme)
        "course_schedule" -> openCourseSchedule(context, isDarkTheme)
        "campus_apps" -> openCampusApps(context, isDarkTheme)
        "bike" -> openMiniProgram(context) // 🚀 点击小嘚出行，直接拉起微信小程序
        "campus_network" -> openCampusNetwork(context, isDarkTheme)
        "express_pickup" -> openExpressPickup(context, isDarkTheme)
        "campus_map" -> openCampusMap(context)
        else -> Toast.makeText(context, "功能开发中", Toast.LENGTH_SHORT).show()
    }
}

fun openWeChatScan(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage("com.tencent.mm")
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } else {
        Toast.makeText(context, "未安装微信", Toast.LENGTH_SHORT).show()
    }
}

fun openAlipayScan(context: Context) {
    try {
        val uri = Uri.parse("alipayqr://platformapi/startapp?saId=10000007")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        val intent = context.packageManager.getLaunchIntentForPackage("com.eg.android.AlipayGphone")
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            Toast.makeText(context, "未安装支付宝", Toast.LENGTH_SHORT).show()
        }
    }
}

fun openCampusApps(context: Context, isDarkTheme: Boolean) {
    try {
        val intent = Intent(context, CampusAppsActivity::class.java).putExtra("isDarkTheme", isDarkTheme).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "无法打开校园应用页面", Toast.LENGTH_SHORT).show()
    }
}

fun openCampusMap(context: Context) {
    try {
        context.startActivity(Intent(context, MapActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(context, "无法打开地图", Toast.LENGTH_SHORT).show()
    }
}

fun openCourseSchedule(context: Context, isDarkTheme: Boolean) {
    try {
        val intent = Intent(context, CourseActivity::class.java).putExtra("isDarkTheme", isDarkTheme).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "无法打开课表", Toast.LENGTH_SHORT).show()
    }
}

fun openCampusNetwork(context: Context, isDarkTheme: Boolean) {
    try {
        val intent = Intent(context, CampusNetworkActivity::class.java).putExtra("isDarkTheme", isDarkTheme).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "无法打开校园网", Toast.LENGTH_SHORT).show()
    }
}

fun openExpressPickup(context: Context, isDarkTheme: Boolean) {
    try {
        val intent = Intent(context, ExpressPickupActivity::class.java).putExtra("isDarkTheme", isDarkTheme).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "无法打开快递页面", Toast.LENGTH_SHORT).show()
    }
}

fun openCardActivity(context: Context, isDarkTheme: Boolean) {
    try {
        val intent = Intent(context, CardActivity::class.java).putExtra("isDarkTheme", isDarkTheme).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "无法打开校园卡", Toast.LENGTH_SHORT).show()
    }
}
