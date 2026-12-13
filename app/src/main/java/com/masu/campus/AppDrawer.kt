package com.masu.campus

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masu.campus.ui.components.fetchRemoteVersionInfo
import com.masu.campus.ui.components.magneticPress
import com.masu.campus.ui.components.velocityDeform
import com.masu.campus.ui.theme.AppPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.system.exitProcess

@Composable
fun AppDrawer(
    progress: Float,
    dragVelocityFactor: Float = 0f,
    onDismiss: () -> Unit,
    context: Context,
    isDarkTheme: Boolean,
    onNavigateTab: (Int) -> Unit,
    onOpenAnnouncement: () -> Unit,
    onOpenHomeOrderEditor: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp.dp
    val drawerWidth = minOf(screenWidthDp * 0.56f, 248.dp)
    val drawerWidthPx = with(LocalDensity.current) { drawerWidth.toPx() }
    val offsetX = -drawerWidthPx + (drawerWidthPx * progress)

    val palette = AppPalette.of(isDarkTheme)
    val (versionName, localCode) = remember { getAppVersionInfo(context) }

    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(drawerWidth)
            .offset { IntOffset(offsetX.roundToInt(), 0) }
            .velocityDeform(dragVelocityFactor)
            .background(palette.cardBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "MASU Box",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.titleText
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "马院汇校园助手",
                    fontSize = 12.sp,
                    color = palette.descText
                )

                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(12.dp))

                // 按指定顺序排列：最新公告 -> 项目主页 -> 个人中心 -> 检查更新 -> 首页排版 -> 关于软件
                DrawerItem(title = "最新公告", textColor = palette.secondaryText) {
                    onDismiss()
                    onOpenAnnouncement()
                }

                DrawerItem(title = "项目主页", textColor = palette.secondaryText) {
                    onDismiss()
                    openUrlWithSystemChooser(context, "https://henmogt.github.io/MASU-Box/")
                }

                DrawerItem(title = "个人中心", textColor = palette.secondaryText) {
                    onDismiss()
                    onNavigateTab(2)
                }

                DrawerItem(title = "检查更新", textColor = palette.secondaryText) {
                    onDismiss()
                    Toast.makeText(context, "正在检查更新...", Toast.LENGTH_SHORT).show()
                    coroutineScope.launch {
                        val info = fetchRemoteVersionInfo()
                        if (info == null) {
                            Toast.makeText(context, "检查更新失败，请检查网络", Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        if (info.latestVersionCode > localCode) {
                            openUrlWithSystemChooser(context, info.githubReleaseUrl)
                        } else {
                            Toast.makeText(context, "当前已是最新版本 (v$versionName)", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                DrawerItem(title = "首页排版", textColor = palette.secondaryText) {
                    onDismiss()
                    onOpenHomeOrderEditor()
                }

                DrawerItem(title = "关于软件", textColor = palette.secondaryText) {
                    onDismiss()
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

            Column {
                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(12.dp))
                DrawerItem(title = "退出应用", textColor = palette.accentRed) {
                    try {
                        val activity = context as? Activity
                        activity?.finish() ?: exitProcess(0)
                    } catch (_: Exception) {
                        exitProcess(0)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "v$versionName Campus",
                    fontSize = 11.sp,
                    color = palette.descText,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun DrawerItem(title: String, textColor: Color, onClick: () -> Unit) {
    Text(
        text = title,
        color = textColor,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .fillMaxWidth()
            .magneticPress(maxPullDp = 2.5f)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 12.dp)
    )
}
