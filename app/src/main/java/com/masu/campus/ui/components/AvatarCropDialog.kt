package com.masu.campus.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.masu.campus.ui.theme.AppPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * 头像框选裁剪弹窗：
 * 支持单指拖动、双指缩放及滑块微调，圆形框选实时预览，
 * 确认后按精确选区裁剪为 512x512 并持久化至应用私有目录（避免相册 URI 权限失效）。
 */
@Composable
fun AvatarCropDialog(
    sourceUri: Uri,
    isDarkTheme: Boolean,
    onDismiss: () -> Unit,
    onCropped: (Uri) -> Unit
) {
    val context = LocalContext.current
    val palette = AppPalette.of(isDarkTheme)
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    var userScale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var viewportPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(sourceUri) {
        isLoading = true
        sourceBitmap = decodeOrientedBitmapForCrop(context, sourceUri, maxDimPx = 1440)
        isLoading = false
    }

    fun clampOffsets(scale: Float, rawX: Float, rawY: Float): Pair<Float, Float> {
        val bmp = sourceBitmap ?: return 0f to 0f
        if (viewportPx <= 0) return 0f to 0f
        val vp = viewportPx.toFloat()
        val baseScale = maxOf(vp / bmp.width.toFloat(), vp / bmp.height.toFloat())
        val dispW = bmp.width * baseScale * scale
        val dispH = bmp.height * baseScale * scale
        val maxX = ((dispW - vp) / 2f).coerceAtLeast(0f)
        val maxY = ((dispH - vp) / 2f).coerceAtLeast(0f)
        return rawX.coerceIn(-maxX, maxX) to rawY.coerceIn(-maxY, maxY)
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.cardBg,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "框选头像区域",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.titleText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "单指拖动位置 · 双指或下方滑块缩放",
                    fontSize = 12.sp,
                    color = palette.descText
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 裁剪画布区域
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0F172A))
                        .onSizeChanged { viewportPx = it.width }
                        .pointerInput(sourceBitmap, viewportPx) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (userScale * zoom).coerceIn(1f, 4f)
                                val (clampedX, clampedY) = clampOffsets(
                                    scale = nextScale,
                                    rawX = offsetX + pan.x,
                                    rawY = offsetY + pan.y
                                )
                                userScale = nextScale
                                offsetX = clampedX
                                offsetY = clampedY
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = sourceBitmap
                    when {
                        isLoading -> {
                            CircularProgressIndicator(color = palette.accentBlue)
                        }
                        bmp == null -> {
                            Text(
                                text = "无法读取该图片，请换一张重试",
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                        else -> {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "待裁剪头像",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = userScale
                                        scaleY = userScale
                                        translationX = offsetX
                                        translationY = offsetY
                                    }
                            )

                            // 圆形镂空遮罩 + 柔和三分辅助线
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val fullRect = Rect(0f, 0f, size.width, size.height)
                                val inset = 6.dp.toPx()
                                val circleRect = Rect(
                                    inset,
                                    inset,
                                    size.width - inset,
                                    size.height - inset
                                )
                                val rectPath = Path().apply { addRect(fullRect) }
                                val circlePath = Path().apply { addOval(circleRect) }
                                val maskPath = Path().apply {
                                    op(rectPath, circlePath, PathOperation.Difference)
                                }
                                drawPath(
                                    path = maskPath,
                                    color = Color.Black.copy(alpha = 0.56f)
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.92f),
                                    radius = circleRect.width / 2f,
                                    center = circleRect.center,
                                    style = Stroke(width = 1.6.dp.toPx())
                                )
                                // 细微十字定位参考线
                                val guideColor = Color.White.copy(alpha = 0.22f)
                                val third = size.width / 3f
                                drawLine(guideColor, Offset(third, inset), Offset(third, size.height - inset), 0.7.dp.toPx())
                                drawLine(guideColor, Offset(third * 2f, inset), Offset(third * 2f, size.height - inset), 0.7.dp.toPx())
                                drawLine(guideColor, Offset(inset, third), Offset(size.width - inset, third), 0.7.dp.toPx())
                                drawLine(guideColor, Offset(inset, third * 2f), Offset(size.width - inset, third * 2f), 0.7.dp.toPx())
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 缩放微调滑块，单手也能轻松精调
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "缩放", fontSize = 12.sp, color = palette.descText)
                    Spacer(modifier = Modifier.width(10.dp))
                    Slider(
                        value = userScale,
                        onValueChange = { newScale ->
                            val (cx, cy) = clampOffsets(newScale, offsetX, offsetY)
                            userScale = newScale
                            offsetX = cx
                            offsetY = cy
                        },
                        valueRange = 1f..4f,
                        enabled = sourceBitmap != null && !isSaving,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            userScale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                        enabled = sourceBitmap != null && !isSaving
                    ) {
                        Text("重置", fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = {
                            val bmp = sourceBitmap ?: return@Button
                            if (viewportPx <= 0) return@Button
                            isSaving = true
                            scope.launch {
                                val savedUri = cropAndSaveAvatar(
                                    context = context,
                                    source = bmp,
                                    viewportPx = viewportPx.toFloat(),
                                    userScale = userScale,
                                    offsetX = offsetX,
                                    offsetY = offsetY
                                )
                                isSaving = false
                                if (savedUri != null) {
                                    onCropped(savedUri)
                                } else {
                                    onDismiss()
                                }
                            }
                        },
                        enabled = sourceBitmap != null && !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Text("确认裁剪", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun decodeOrientedBitmapForCrop(
    context: Context,
    uri: Uri,
    maxDimPx: Int
): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        var sampleSize = 1
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w > maxDimPx || h > maxDimPx) {
            while ((w / (sampleSize * 2)) >= maxDimPx || (h / (sampleSize * 2)) >= maxDimPx) {
                sampleSize *= 2
            }
        }

        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
        } ?: return@withContext null

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return@withContext decoded
        }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
    } catch (_: Exception) {
        null
    }
}

private suspend fun cropAndSaveAvatar(
    context: Context,
    source: Bitmap,
    viewportPx: Float,
    userScale: Float,
    offsetX: Float,
    offsetY: Float
): Uri? = withContext(Dispatchers.IO) {
    try {
        val baseScale = maxOf(viewportPx / source.width.toFloat(), viewportPx / source.height.toFloat())
        val totalScale = (baseScale * userScale).coerceAtLeast(0.001f)

        val cropSideBmp = viewportPx / totalScale
        val centerXBmp = source.width / 2f - offsetX / totalScale
        val centerYBmp = source.height / 2f - offsetY / totalScale

        val left = (centerXBmp - cropSideBmp / 2f).roundToInt().coerceIn(0, source.width - 1)
        val top = (centerYBmp - cropSideBmp / 2f).roundToInt().coerceIn(0, source.height - 1)
        val maxSide = minOf(source.width - left, source.height - top).coerceAtLeast(1)
        val side = cropSideBmp.roundToInt().coerceIn(1, maxSide)

        val cropped = Bitmap.createBitmap(source, left, top, side, side)
        val finalBmp = if (side != 512) {
            Bitmap.createScaledBitmap(cropped, 512, 512, true).also {
                if (it !== cropped) cropped.recycle()
            }
        } else {
            cropped
        }

        // 清理旧裁剪头像文件，避免私有目录堆积
        context.filesDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("user_avatar_") && f.name.endsWith(".jpg")) {
                f.delete()
            }
        }

        val outFile = File(context.filesDir, "user_avatar_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        finalBmp.recycle()

        Uri.fromFile(outFile)
    } catch (_: Exception) {
        null
    }
}
