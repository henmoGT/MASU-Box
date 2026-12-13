package com.masu.campus

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.MasuTopBar
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.ThemePrefs

data class CampusAppItem(
    val title: String,
    val subtitle: String,
    val packageName: String?,
    val webUrl: String,
    val icon: ImageVector = Icons.Default.Apps,
    val accentColor: Color = Color(0xFF3B82F6)
)

class CampusAppsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val isDarkTheme = ThemePrefs.resolveForActivity(this, isSystemInDarkTheme())
            val uiStyle = remember { ThemePrefs.loadUiStyle(this) }
            val palette = AppPalette.of(isDarkTheme)

            AppTheme(darkTheme = isDarkTheme) {
                // 保留全部校园应用（含教务系统副本）
                val apps = rememberAppsList()

                Scaffold(
                    containerColor = palette.containerBg,
                    topBar = {
                        MasuTopBar(
                            title = "校园应用聚合",
                            subtitle = "已安装自动跳转 · 未安装网页直达",
                            isDarkTheme = isDarkTheme,
                            onBackClick = { finish() }
                        )
                    }
                ) { innerPadding ->
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        items(apps) { app ->
                            MasuCard(
                                isDarkTheme = isDarkTheme,
                                uiStyle = uiStyle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(114.dp),
                                onClick = {
                                    try {
                                        val launchIntent = app.packageName?.let {
                                            packageManager.getLaunchIntentForPackage(it)
                                        }
                                        if (launchIntent != null) {
                                            startActivity(launchIntent)
                                        } else {
                                            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(app.webUrl))
                                            startActivity(webIntent)
                                        }
                                    } catch (_: Exception) {
                                        Toast.makeText(this@CampusAppsActivity, "无法打开该应用", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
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
                                            .background(app.accentColor.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = app.icon,
                                            contentDescription = app.title,
                                            tint = app.accentColor,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = app.title,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.titleText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = app.subtitle,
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
                }
            }
        }
    }

    private fun rememberAppsList(): List<CampusAppItem> = listOf(
        CampusAppItem("教务系统", "成绩课表与选课", null, "https://jwxt.masu.edu.cn/eams/home.action", Icons.Default.School, Color(0xFF3B82F6)),
        CampusAppItem("学习通", "超星学习通", "com.chaoxing.mobile", "https://i.chaoxing.com/", Icons.Default.MenuBook, Color(0xFF0EA5E9)),
        CampusAppItem("今日校园", "综合校园服务", "com.wisedu.cpdaily", "https://www.cpdaily.com/", Icons.Default.Apps, Color(0xFF6366F1)),
        CampusAppItem("步道乐跑", "阳光体育跑步", "com.lptiyu.tanke", "https://www.lptiyu.cn/", Icons.Default.DirectionsRun, Color(0xFF10B981)),
        CampusAppItem("到梦空间", "第二课堂活动", "com.jingcai.apps.qualitydev", "https://www.dmkj.cn/", Icons.Default.EmojiEvents, Color(0xFFF59E0B)),
        CampusAppItem("志愿汇", "志愿服务时长", "com.zzw.october", "https://www.zyh.cn/", Icons.Default.VolunteerActivism, Color(0xFFEF4444)),
        CampusAppItem("iTEST爱考试", "英语测评考试", "cn.unipus.itest.student", "https://itest.unipus.cn/", Icons.Default.Quiz, Color(0xFF8B5CF6)),
        CampusAppItem("学信网", "学籍学历查询", "cn.com.chsi.chsiapp", "https://www.chsi.com.cn/", Icons.Default.Badge, Color(0xFF14B8A6)),
        CampusAppItem("U校园AI版", "外语学习平台", "cn.unipus.cloud", "https://u.unipus.cn/", Icons.Default.Language, Color(0xFF3B82F6)),
        CampusAppItem("FiF口语", "外语口语训练", "com.fifedu.tsdx", "https://www.fifedu.com/", Icons.Default.RecordVoiceOver, Color(0xFFEC4899))
    )
}
