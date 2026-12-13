package com.masu.campus

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.masu.campus.ui.components.ChannelQRDialog
import com.masu.campus.ui.components.ExpandableImageDialog
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.MasuTopBar
import com.masu.campus.ui.components.fetchRemoteVersionInfo
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.AppUiStyle
import com.masu.campus.ui.theme.ThemePrefs
import kotlinx.coroutines.launch

class AboutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val (currentVersionName, localVersionCode) = getAppVersionInfo(this)

        setContent {
            val isDarkTheme = ThemePrefs.resolveForActivity(this, isSystemInDarkTheme())
            val uiStyle = remember { ThemePrefs.loadUiStyle(this) }
            val palette = AppPalette.of(isDarkTheme)
            val scope = rememberCoroutineScope()

            AppTheme(darkTheme = isDarkTheme) {
                var showChannelDialog by remember { mutableStateOf(false) }
                var showDonateDialog by remember { mutableStateOf(false) }
                var showPrivacyDialog by remember { mutableStateOf(false) }
                var showAgreementDialog by remember { mutableStateOf(false) }
                var isCheckingUpdate by remember { mutableStateOf(false) }

                Scaffold(
                    containerColor = palette.containerBg,
                    topBar = {
                        MasuTopBar(
                            title = "关于软件",
                            isDarkTheme = isDarkTheme,
                            onBackClick = { finish() }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(modifier = Modifier.height(20.dp))

                            Box(
                                modifier = Modifier
                                    .size(78.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentBlue.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = "🌲", fontSize = 42.sp)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "马院汇 · MASU Box",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.titleText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "千里之行，始于足下 · v$currentVersionName",
                                fontSize = 13.sp,
                                color = palette.descText
                            )

                            Spacer(modifier = Modifier.height(28.dp))

                            AboutItem(
                                icon = "☕",
                                title = "打赏支持",
                                subtitle = "独立开发制作不易，您的支持是我坚持下去的动力！",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            ) {
                                showDonateDialog = true
                            }

                            AboutItem(
                                icon = "🐧",
                                title = "加入 QQ 频道",
                                subtitle = "点击查看频道二维码与反馈交流",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            ) {
                                showChannelDialog = true
                            }

                            AboutItem(
                                icon = "🔗",
                                title = "项目开源与分享",
                                subtitle = "前往 GitHub 查看源码，顺手给个 Star 吧！",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            ) {
                                val githubUrl = "https://github.com/henmoGT/MASU-Box"
                                openUrlWithSystemChooser(this@AboutActivity, githubUrl)
                            }

                            AboutItem(
                                icon = "📊",
                                title = if (isCheckingUpdate) "正在检查更新..." else "检查更新",
                                subtitle = "当前版本：v$currentVersionName（点击检测新版本）",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            ) {
                                if (isCheckingUpdate) return@AboutItem
                                isCheckingUpdate = true
                                Toast.makeText(this@AboutActivity, "正在检查更新...", Toast.LENGTH_SHORT).show()

                                scope.launch {
                                    val info = fetchRemoteVersionInfo()
                                    isCheckingUpdate = false
                                    if (info == null) {
                                        Toast.makeText(this@AboutActivity, "检查更新失败，请检查网络", Toast.LENGTH_SHORT).show()
                                        return@launch
                                    }
                                    if (info.latestVersionCode > localVersionCode) {
                                        val targetUrl = info.downloadUrl.ifBlank { "https://henmo.lanzout.com/b00l33ogkj" }
                                        Toast.makeText(
                                            this@AboutActivity,
                                            "发现新版本 v${info.latestVersionName}，正在打开下载链接...",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        openUrlWithSystemChooser(this@AboutActivity, targetUrl)
                                    } else {
                                        Toast.makeText(
                                            this@AboutActivity,
                                            "当前已是最新版本 (v$currentVersionName)，无需更新！",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(32.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                Text(
                                    text = "隐私政策",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.accentSuccess,
                                    modifier = Modifier.clickable { showPrivacyDialog = true }
                                )
                                Text(
                                    text = "用户协议",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.accentSuccess,
                                    modifier = Modifier.clickable { showAgreementDialog = true }
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = "作者：宫泽羽生/痕墨\n特别鸣谢：Gemini, ChatGPT",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = palette.descText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Copyright © 2026 henmo. All Rights Reserved.",
                                fontSize = 10.sp,
                                color = palette.descText
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                        }

                        if (showChannelDialog) {
                            ChannelQRDialog(
                                context = this@AboutActivity,
                                channelId = "masu404404",
                                isDarkTheme = isDarkTheme,
                                onDismiss = { showChannelDialog = false }
                            )
                        }

                        if (showDonateDialog) {
                            ExpandableImageDialog(
                                title = "☕ 赞赏支持",
                                subtitle = "感谢您的认可，请我喝杯咖啡吧！",
                                painter = painterResource(id = R.drawable.donate_qr),
                                contentDescription = "赞赏收款码",
                                isDarkTheme = isDarkTheme,
                                onDismiss = { showDonateDialog = false }
                            )
                        }

                        if (showPrivacyDialog) {
                            PolicyDetailDialog(
                                title = "隐私政策",
                                content = "1. 数据收集与存储：\n本软件（马院汇 MASU Box）采用纯本地存储架构。您的所有配置、日程、待办与本地数据均仅保存在您的设备沙盒中，开发者不会主动收集、上传或将您的任何个人隐私数据用于商业用途。\n\n2. 权限说明：\n本软件仅申请必要的网络连接权限用于检查更新与校园网登录，以及本地存储权限，绝不包含任何恶意后台窃取行为。\n\n3. 第三方SDK声明：\n本应用未集成任何第三方商业广告或大数据统计SDK。",
                                isDarkTheme = isDarkTheme,
                                onDismiss = { showPrivacyDialog = false }
                            )
                        }

                        if (showAgreementDialog) {
                            PolicyDetailDialog(
                                title = "用户协议",
                                content = "1. 服务条款：\n马院汇 (MASU Box) 是一款面向校园用户的免费、开源效率辅助工具。用户在遵守国家法律法规及校规的前提下可自由使用。\n\n2. 知识产权：\n本软件由开发者 痕墨 独立开发，并遵循 Apache License 2.0 开源协议发布。软件UI设计、文案等版权归作者所有。\n\n3. 免责声明：\n本软件作为单机效率辅助工具免费提供，开发者不就因使用本软件所产生的任何数据丢失、校园网断连异常等情况承担连带责任。重要数据请用户注意自行备份。",
                                isDarkTheme = isDarkTheme,
                                onDismiss = { showAgreementDialog = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutItem(
    icon: String,
    title: String,
    subtitle: String,
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL,
    onClick: () -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)

    MasuCard(
        isDarkTheme = isDarkTheme,
        uiStyle = uiStyle,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (uiStyle == AppUiStyle.CLASSIC) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.accentBlue.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = icon, fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.width(14.dp))
            } else {
                Text(text = icon, fontSize = 20.sp)
                Spacer(modifier = Modifier.width(16.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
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
            if (uiStyle == AppUiStyle.CLASSIC) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = palette.descText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun PolicyDetailDialog(
    title: String,
    content: String,
    isDarkTheme: Boolean,
    onDismiss: () -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.cardBg,
            border = BorderStroke(0.8.dp, palette.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.titleText
                )

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = content,
                        fontSize = 13.sp,
                        color = palette.secondaryText,
                        lineHeight = 20.sp
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentSuccess),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(text = "我知道了", fontSize = 15.sp, color = Color.White)
                }
            }
        }
    }
}
