package com.masu.campus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masu.campus.ui.components.ChannelQRDialog
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.MasuTopBar
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.AppUiStyle
import com.masu.campus.ui.theme.ThemePrefs

class FaqActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val isDarkTheme = ThemePrefs.resolveForActivity(this, isSystemInDarkTheme())
            val uiStyle = remember { ThemePrefs.loadUiStyle(this) }
            val palette = AppPalette.of(isDarkTheme)

            AppTheme(darkTheme = isDarkTheme) {
                var showChannelDialog by remember { mutableStateOf(false) }

                Scaffold(
                    containerColor = palette.containerBg,
                    topBar = {
                        MasuTopBar(
                            title = "常见问题",
                            subtitle = "使用答疑与注意事项",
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
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            FaqItem(
                                question = "为什么侧边栏和关于页的下载通道不一样？",
                                answer = "• 侧边栏下载：主要提供 GitHub 开源仓库地址，适合直接获取最新版本。\n" +
                                    "• 关于页检查更新：主要提供蓝奏云下载通道（下载密码：1234）。\n" +
                                    "• 注意事项：非电脑端浏览器直接访问蓝奏云可能无法直接解析安装包，通常只能下载压缩包文件，建议使用电脑或根据提示正确解压获取。",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            )

                            FaqItem(
                                question = "为什么无法直接跳转小嘚出行小程序界面？",
                                answer = "微信开放平台要求移动应用与目标第三方小程序建立官方关联并由对方管理员确认。由于暂未取得「小嘚出行」小程序的跨主体关联授权，点击后默认复制小程序名称并引导打开微信首页。",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            )

                            FaqItem(
                                question = "为什么快递身份码验证会失败？",
                                answer = "请注意：一个身份码只能对应一个包裹进行验证，不能同时对应多个包裹，否则系统无法识别匹配从而导致认证失败。如遇其他异常，请尝试清除后台缓存后重试。",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            )

                            FaqItem(
                                question = "校园地图为什么会存在定位偏差？",
                                answer = "应用内的校园地图采用的是学校官方手绘地图，因此在绝对经纬度对齐上可能会与手机实时卫星定位存在轻微的兼容性误差，此为正常现象，不影响大致路线参考。",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            )

                            FaqItem(
                                question = "WLAN（校园网）连接后为什么会出现认证失败或地区差异？",
                                answer = "• 校园网在不同区域连接速度和信号覆盖可能存在一定差异。\n" +
                                    "• 网络的具体连接状态主要由手机系统底层机制决定。\n" +
                                    "• 若开启了手机的“双 Wi-Fi 加速”或“移动网络智能加速”，可能会同时连接 5G/2.4G 频段引发冲突导致认证失败，建议关闭双 Wi-Fi 加速后重试。",
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            MasuCard(
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { showChannelDialog = true }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "💬 遇到其他问题？点击进行问题反馈",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.accentSuccess
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "加入 QQ 频道进行反馈交流",
                                        fontSize = 12.sp,
                                        color = palette.descText
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))
                        }

                        if (showChannelDialog) {
                            ChannelQRDialog(
                                context = this@FaqActivity,
                                channelId = "masu404404",
                                isDarkTheme = isDarkTheme,
                                onDismiss = { showChannelDialog = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FaqItem(
    question: String,
    answer: String,
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL
) {
    val palette = AppPalette.of(isDarkTheme)

    MasuCard(
        isDarkTheme = isDarkTheme,
        uiStyle = uiStyle,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Text(
                text = question,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = palette.titleText
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = answer,
                fontSize = 13.sp,
                color = palette.descText,
                lineHeight = 20.sp
            )
        }
    }
}
