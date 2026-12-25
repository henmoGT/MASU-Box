package com.masu.campus.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.masu.campus.R
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppUiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 统一二级页面顶部栏，兼容状态栏内边距与深浅色配色。
 */
@Composable
fun MasuTopBar(
    title: String,
    isDarkTheme: Boolean,
    onBackClick: () -> Unit,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val palette = AppPalette.of(isDarkTheme)
    Surface(
        color = palette.topBarBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.magneticPress(maxPullDp = 2.5f)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.titleText
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.titleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            color = palette.descText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
            HorizontalDivider(
                color = palette.divider.copy(alpha = 0.6f),
                thickness = 0.5.dp
            )
        }
    }
}

/**
 * 统一质感卡片容器：
 * - 极简风格（MINIMAL）：还原原版浅色新拟态柔和双层光影，无生硬描边；
 * - 经典风格（CLASSIC）：带柔和描边与轻阴影层次。
 * 支持可点击磁吸回弹。
 */
@Composable
fun MasuCard(
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL,
    cornerRadius: Dp = 16.dp,
    containerColor: Color? = null,
    enableMagnetic: Boolean = true,
    onPressedChanged: (Boolean) -> Unit = {},
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = AppPalette.of(isDarkTheme)
    val useNeumorphic = uiStyle == AppUiStyle.MINIMAL

    val baseModifier = if (useNeumorphic) {
        modifier.neumorphicSurface(
            isDarkTheme = isDarkTheme,
            cornerRadius = cornerRadius
        )
    } else {
        modifier
    }

    val interactiveModifier = if (onClick != null) {
        baseModifier
            .magneticPress(
                enabled = enableMagnetic,
                onPressedChanged = onPressedChanged
            )
            .clip(RoundedCornerShape(cornerRadius))
            .clickable(onClick = onClick)
    } else {
        baseModifier
    }

    Card(
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor ?: palette.cardBg),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (useNeumorphic || isDarkTheme) 0.dp else 3.dp
        ),
        border = if (useNeumorphic) {
            null
        } else {
            BorderStroke(
                width = 0.8.dp,
                color = if (isDarkTheme) palette.cardBorder else palette.cardBorder.copy(alpha = 0.85f)
            )
        },
        modifier = interactiveModifier,
        content = content
    )
}

/**
 * 6. Shared-element Image Expansion：
 * 平滑弹性放大展开图片/二维码预览层，点击外部或关闭时收起。
 */
@Composable
fun ExpandableImageDialog(
    title: String,
    subtitle: String,
    painter: Painter,
    contentDescription: String,
    isDarkTheme: Boolean,
    onDismiss: () -> Unit,
    primaryButtonText: String? = null,
    onPrimaryClick: (() -> Unit)? = null
) {
    val palette = AppPalette.of(isDarkTheme)
    val scope = rememberCoroutineScope()
    val expandAnim = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        expandAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)
        )
    }

    fun closeWithAnimation() {
        scope.launch {
            expandAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f)
            )
            onDismiss()
        }
    }

    val progress = expandAnim.value.coerceIn(0f, 1.1f)
    val cardScale = 0.55f + 0.45f * progress
    val scrimAlpha = (0.56f * progress).coerceIn(0f, 0.56f)

    Dialog(
        onDismissRequest = { closeWithAnimation() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { closeWithAnimation() },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape((28 - 4 * progress).coerceIn(20f, 28f).dp),
                color = palette.cardBg,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = progress.coerceIn(0f, 1f)
                    }
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {}
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.titleText
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = palette.descText
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Image(
                        painter = painter,
                        contentDescription = contentDescription,
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    if (!primaryButtonText.isNullOrBlank() && onPrimaryClick != null) {
                        Button(
                            onClick = {
                                onPrimaryClick()
                                closeWithAnimation()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentSuccess),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .magneticPress()
                        ) {
                            Text(
                                text = primaryButtonText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    TextButton(onClick = { closeWithAnimation() }) {
                        Text(
                            text = "关闭",
                            fontSize = 13.sp,
                            color = palette.descText
                        )
                    }
                }
            }
        }
    }
}

/**
 * 公共 QQ 频道二维码展开弹窗，供关于页与常见问题页复用。
 */
@Composable
fun ChannelQRDialog(
    context: Context,
    channelId: String,
    isDarkTheme: Boolean,
    onDismiss: () -> Unit
) {
    ExpandableImageDialog(
        title = "马院汇 · QQ 频道",
        subtitle = "频道号：$channelId",
        painter = painterResource(id = R.drawable.qq_channel_qr),
        contentDescription = "QQ频道二维码",
        isDarkTheme = isDarkTheme,
        onDismiss = onDismiss,
        primaryButtonText = "复制频道号",
        onPrimaryClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Channel ID", channelId)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(context, "频道号 $channelId 已复制，快去QQ搜索吧！", Toast.LENGTH_SHORT).show()
        }
    )
}

/**
 * 在 IO 线程安全采样解码用户头像，防止主线程阻塞、流泄漏与大图 OOM。
 */
suspend fun decodeSampledAvatarBitmap(
    context: Context,
    uriString: String,
    reqSizePx: Int = 256
): Bitmap? = withContext(Dispatchers.IO) {
    if (uriString.isBlank()) return@withContext null
    try {
        val uri = Uri.parse(uriString)
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }

        var sampleSize = 1
        val width = boundsOptions.outWidth
        val height = boundsOptions.outHeight
        if (width > reqSizePx || height > reqSizePx) {
            val halfWidth = width / 2
            val halfHeight = height / 2
            while ((halfWidth / sampleSize) >= reqSizePx && (halfHeight / sampleSize) >= reqSizePx) {
                sampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    } catch (_: Exception) {
        null
    }
}

data class RemoteVersionInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val isForce: Boolean,
    val minSupportedVersionCode: Int = 0,
    val desc: String,
    val downloadUrl: String,
    val githubReleaseUrl: String
)

/**
 * 统一拉取云端版本更新配置。
 */
suspend fun fetchRemoteVersionInfo(): RemoteVersionInfo? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        val url = URL("https://henmogt.github.io/MASU-Box/version.json")
        connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 3500
            readTimeout = 3500
        }
        if (connection.responseCode == 200) {
            val jsonStr = connection.inputStream.bufferedReader().use { it.readText() }
            val jsonObj = JSONObject(jsonStr)
            val fallbackUrl = "https://github.com/henmoGT/MASU-Box/releases"
            val directUrl = jsonObj.optString("url", "")
            // 同时兼容 githubUrl 与历史字段 githupUrl
            val githubRelease = jsonObj.optString("githubUrl", "")
                .ifBlank { jsonObj.optString("githupUrl", "") }
                .ifBlank { directUrl.ifBlank { fallbackUrl } }
            RemoteVersionInfo(
                latestVersionCode = jsonObj.optInt("latestVersionCode", 1),
                latestVersionName = jsonObj.optString("latestVersionName", "1.0.0"),
                isForce = jsonObj.optBoolean("isForce", false),
                minSupportedVersionCode = jsonObj.optInt("minSupportedVersionCode", 0),
                desc = jsonObj.optString("desc", ""),
                downloadUrl = directUrl,
                githubReleaseUrl = githubRelease
            )
        } else {
            null
        }
    } catch (_: Exception) {
        null
    } finally {
        connection?.disconnect()
    }
}
