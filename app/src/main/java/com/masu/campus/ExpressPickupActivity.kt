package com.masu.campus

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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.MasuTopBar
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.AppUiStyle
import com.masu.campus.ui.theme.ThemePrefs

class ExpressPickupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val isDarkTheme = ThemePrefs.resolveForActivity(this, isSystemInDarkTheme())
            val uiStyle = remember { ThemePrefs.loadUiStyle(this) }
            AppTheme(darkTheme = isDarkTheme) {
                ExpressPickupScreen(
                    isDarkTheme = isDarkTheme,
                    uiStyle = uiStyle,
                    onBackClick = { finish() }
                )
            }
        }
    }
}

@Composable
fun ExpressPickupScreen(
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val palette = AppPalette.of(isDarkTheme)

    Scaffold(
        containerColor = palette.containerBg,
        topBar = {
            MasuTopBar(
                title = "快递取件",
                subtitle = "身份码与取件码一键直达",
                isDarkTheme = isDarkTheme,
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MasuCard(
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle,
                containerColor = palette.accentOrange.copy(alpha = if (isDarkTheme) 0.14f else 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "身份码展示快人一步 · 若遇验证失败，请先清除对应快递软件后台后重试。",
                    fontSize = 12.sp,
                    color = palette.secondaryText,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            // ==================== 第一板块：取件身份码 ====================
            SectionTitle(
                title = "取件身份码",
                subtitle = "出站扫码快捷展示",
                isDarkTheme = isDarkTheme
            )

            ActionCard(
                icon = Icons.Default.QrCode2,
                title = "淘宝身份码",
                subtitle = "直达校园驿站，点底部第 3 项「身份码」",
                accentColor = Color(0xFFFF9800),
                darkContainerColor = Color(0xFF2B2118),
                darkTextColor = Color(0xFFFFB74D),
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle
            ) {
                val tbSchoolUrl = "https://pages-fast.m.taobao.com/wow/z/uniapp/1100333/last-mile-fe/m-end-school-tab/home"
                val tbUri = "taobao://m.taobao.com/tbopen/index.html?h5Url=" + Uri.encode(tbSchoolUrl)
                openWithUris(
                    context = context,
                    uris = arrayOf(tbUri),
                    webUri = tbSchoolUrl,
                    packageName = "com.taobao.taobao",
                    appName = "淘宝"
                )
            }

            ActionCard(
                icon = Icons.Default.QrCode2,
                title = "拼多多身份码",
                subtitle = "打开拼多多身份码",
                accentColor = Color(0xFFE53935),
                darkContainerColor = Color(0xFF2D1B1B),
                darkTextColor = Color(0xFFE57373),
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle
            ) {
                openWithUris(
                    context = context,
                    uris = arrayOf(
                        "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11&refer_page_name=login&refer_page_sn=10169",
                        "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11",
                        "pinduoduo://com.xunmeng.pinduoduo/mdkd/package"
                    ),
                    webUri = "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0",
                    packageName = "com.xunmeng.pinduoduo",
                    appName = "拼多多"
                )
            }

            // ==================== 第二板块：待取包裹与菜鸟 ====================
            Spacer(modifier = Modifier.height(6.dp))
            SectionTitle(
                title = "平台待取包裹",
                subtitle = "出发前核对取件码",
                isDarkTheme = isDarkTheme
            )

            ActionCard(
                icon = Icons.Default.Inventory2,
                title = "菜鸟驿站",
                subtitle = "查看菜鸟包裹取件码",
                accentColor = Color(0xFF10B981),
                darkContainerColor = Color(0xFF192B22),
                darkTextColor = Color(0xFF81C784),
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle
            ) {
                val aliCainiaoUri = "taobao://m.taobao.com/tbopen/index.html?h5Url=" +
                    Uri.encode("https://market.m.taobao.com/app/cn-yz/multi-activity/authCode.html?bizEntry=ALIPAY_GUOGUO")
                openWithUris(
                    context = context,
                    uris = arrayOf(aliCainiaoUri, "cainiao://desktop/station_code"),
                    webUri = "https://market.m.taobao.com/app/cn-yz/multi-activity/authCode.html?bizEntry=ALIPAY_GUOGUO",
                    packageName = "com.cainiao.wireless",
                    appName = "菜鸟",
                    fallbackToMain = true
                )
            }

            ActionCard(
                icon = Icons.Default.Inventory2,
                title = "淘宝待取包裹",
                subtitle = "查看淘宝菜鸟驿站待取列表",
                accentColor = Color(0xFFF59E0B),
                darkContainerColor = Color(0xFF2B2118),
                darkTextColor = Color(0xFFFFCC80),
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle
            ) {
                val tbPendingUri = "taobao://m.taobao.com/tbopen/index.html?h5Url=" +
                    Uri.encode("https://pages-fast.m.taobao.com/wow/z/uniapp/1100333/last-mile-fe/m-end-school-tab/home")
                openWithUris(
                    context = context,
                    uris = arrayOf(tbPendingUri),
                    webUri = "https://pages-fast.m.taobao.com/wow/z/uniapp/1100333/last-mile-fe/m-end-school-tab/home",
                    packageName = "com.taobao.taobao",
                    appName = "淘宝"
                )
            }

            ActionCard(
                icon = Icons.Default.Inventory2,
                title = "拼多多待取包裹",
                subtitle = "查看拼多多菜鸟包裹待取列表",
                accentColor = Color(0xFFEF5350),
                darkContainerColor = Color(0xFF2D1B1B),
                darkTextColor = Color(0xFFEF9A9A),
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle
            ) {
                openWithUris(
                    context = context,
                    uris = arrayOf("pinduoduo://com.xunmeng.pinduoduo/mdkd/package"),
                    webUri = "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0",
                    packageName = "com.xunmeng.pinduoduo",
                    appName = "拼多多"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String, isDarkTheme: Boolean) {
    val palette = AppPalette.of(isDarkTheme)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = palette.titleText
        )
        Text(
            text = subtitle,
            fontSize = 12.sp,
            color = palette.descText
        )
    }
}

@Composable
fun ActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    darkContainerColor: Color,
    darkTextColor: Color,
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL,
    onClick: () -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)
    val containerColor = if (isDarkTheme) darkContainerColor else palette.cardBg
    val titleColor = if (isDarkTheme) darkTextColor else palette.titleText
    val subtitleColor = if (isDarkTheme) darkTextColor.copy(alpha = 0.85f) else palette.descText

    MasuCard(
        isDarkTheme = isDarkTheme,
        uiStyle = uiStyle,
        containerColor = containerColor,
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (isDarkTheme) darkTextColor else accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = subtitleColor
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = subtitleColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

fun openWithUris(
    context: Context,
    uris: Array<String>,
    webUri: String,
    packageName: String,
    appName: String,
    fallbackToMain: Boolean = false
) {
    for (uriStr in uris) {
        if (tryStartActivity(context, uriStr, packageName)) {
            return
        }
    }

    if (fallbackToMain && (tryOpenInstalledApp(context, packageName) || tryOpenInstalledApp(context, "$packageName.lite"))) {
        Toast.makeText(context, "已为您打开 $appName", Toast.LENGTH_SHORT).show()
        return
    }

    try {
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webIntent)
    } catch (_: Exception) {
        Toast.makeText(context, "暂时无法打开 $appName，请确认是否已安装", Toast.LENGTH_SHORT).show()
    }
}

fun tryStartActivity(context: Context, uriString: String, packageName: String?): Boolean {
    return try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
            if (!packageName.isNullOrEmpty()) {
                setPackage(packageName)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val resolveInfo = context.packageManager.resolveActivity(intent, 0)
        if (resolveInfo != null) {
            context.startActivity(intent)
            true
        } else {
            false
        }
    } catch (_: Exception) {
        false
    }
}

fun tryOpenInstalledApp(context: Context, packageName: String): Boolean {
    return try {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            context.startActivity(launchIntent)
            true
        } else {
            false
        }
    } catch (_: Exception) {
        false
    }
}
