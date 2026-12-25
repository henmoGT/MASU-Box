package com.masu.campus

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.MasuTopBar
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.AppUiStyle
import com.masu.campus.ui.theme.ThemePrefs

class CardActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val isDarkTheme = ThemePrefs.resolveForActivity(this, isSystemInDarkTheme())
            val uiStyle = androidx.compose.runtime.remember { ThemePrefs.loadUiStyle(this) }
            val palette = AppPalette.of(isDarkTheme)

            AppTheme(darkTheme = isDarkTheme) {
                Scaffold(
                    containerColor = palette.containerBg,
                    topBar = {
                        MasuTopBar(
                            title = "校园一卡通",
                            subtitle = "优先直达易校园 · 保留微信校付宝备用",
                            isDarkTheme = isDarkTheme,
                            onBackClick = { finish() }
                        )
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        MasuCard(
                            isDarkTheme = isDarkTheme,
                            uiStyle = uiStyle,
                            containerColor = palette.accentBlue.copy(alpha = if (isDarkTheme) 0.14f else 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "推荐使用「易校园」App 直接刷付款码、充值、查余额与缴电费网费；若未安装易校园，也可使用下方微信校付宝备用链接。",
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = palette.secondaryText,
                                modifier = Modifier.padding(16.dp)
                            )
                        }

                        CardItem(
                            icon = Icons.Default.QrCodeScanner,
                            title = "一键打开易校园（推荐）",
                            desc = "付款码、卡充值、余额明细、挂失与缴电费网费一站直达",
                            accentColor = palette.accentBlue,
                            isDarkTheme = isDarkTheme,
                            uiStyle = uiStyle
                        ) {
                            openYiXiaoYuan()
                        }

                        CardItem(
                            icon = Icons.Default.CreditCard,
                            title = "一卡通主页 / 在线充值（微信备用）",
                            desc = "自动复制官方校付宝链接并唤起微信粘贴打开",
                            accentColor = palette.accentGreen,
                            isDarkTheme = isDarkTheme,
                            uiStyle = uiStyle
                        ) {
                            openXiaoFuBaoWeChat()
                        }

                        CardItem(
                            icon = Icons.Default.LockReset,
                            title = "校园卡挂失与密码修改",
                            desc = "如有遗失，建议前往一食堂 1 楼自助补卡机处办理",
                            accentColor = palette.accentBlue,
                            isDarkTheme = isDarkTheme,
                            uiStyle = uiStyle
                        ) {
                            openXiaoFuBaoWeChat()
                        }

                        CardItem(
                            icon = Icons.Default.Bolt,
                            title = "电费网费等充值 / 查询",
                            desc = "查看宿舍电费、校园网充值等配套服务",
                            accentColor = palette.accentOrange,
                            isDarkTheme = isDarkTheme,
                            uiStyle = uiStyle
                        ) {
                            openXiaoFuBaoWeChat()
                        }
                    }
                }
            }
        }
    }

    private fun openYiXiaoYuan() {
        val pkg = "cn.com.yunma.school.app"
        try {
            val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launchIntent)
            } else {
                Toast.makeText(this, "未检测到易校园 App，正在打开官网下载页", Toast.LENGTH_SHORT).show()
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.xiaofubao.com/")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(webIntent)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "无法打开易校园：${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openXiaoFuBaoWeChat() {
        val targetUrl = "https://webapp.xiaofubao.com/card/card_home.shtml?platform=WECHAT_H5&schoolCode=qt027&thirdAppid=wx8fddf03d92fd6fa9"
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("XiaoFuBaoUrl", targetUrl)
            clipboard.setPrimaryClip(clip)

            val wxIntent = packageManager.getLaunchIntentForPackage("com.tencent.mm")
            if (wxIntent != null) {
                wxIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(wxIntent)
                Toast.makeText(this, "链接已复制，请在微信中粘贴打开", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "链接已复制，未检测到微信客户端", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "操作失败：${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun CardItem(
    icon: ImageVector,
    title: String,
    desc: String,
    accentColor: Color,
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL,
    onClick: () -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)

    MasuCard(
        isDarkTheme = isDarkTheme,
        uiStyle = uiStyle,
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .padding(18.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.titleText
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = desc,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = palette.descText
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = palette.descText,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
