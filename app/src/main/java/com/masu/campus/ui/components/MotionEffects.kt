package com.masu.campus.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masu.campus.ui.theme.AppPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 1. Magnetic Attraction + 8. Spring Response：
 * 按压或滑动经过时向触点产生微弱磁吸跟随与弹性压缩，松手后物理回弹。
 * 优化：Move 期间复用 snapTo 避免每帧重复创建协程，Release 时弹簧复位。
 */
fun Modifier.magneticPress(
    enabled: Boolean = true,
    maxPullDp: Float = 3.5f,
    pressScale: Float = 0.965f,
    onPressedChanged: (Boolean) -> Unit = {}
): Modifier = composed {
    if (!enabled) return@composed this

    val scope = rememberCoroutineScope()
    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }
    val density = LocalDensity.current
    val maxPullPx = with(density) { maxPullDp.dp.toPx() }
    val latestOnPressedChanged by rememberUpdatedState(onPressedChanged)

    this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                latestOnPressedChanged(true)

                val centerX = (size.width / 2f).coerceAtLeast(1f)
                val centerY = (size.height / 2f).coerceAtLeast(1f)

                val downDx = ((down.position.x - centerX) / centerX).coerceIn(-1f, 1f) * maxPullPx
                val downDy = ((down.position.y - centerY) / centerY).coerceIn(-1f, 1f) * maxPullPx

                val downJob = scope.launch {
                    launch {
                        scaleAnim.animateTo(
                            pressScale,
                            spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)
                        )
                    }
                    launch { offsetXAnim.animateTo(downDx, spring(stiffness = Spring.StiffnessMedium)) }
                    launch { offsetYAnim.animateTo(downDy, spring(stiffness = Spring.StiffnessMedium)) }
                }

                var moveJob: Job? = null
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Move) {
                            val pos = event.changes.firstOrNull()?.position
                            if (pos != null) {
                                val dx = ((pos.x - centerX) / centerX).coerceIn(-1f, 1f) * maxPullPx
                                val dy = ((pos.y - centerY) / centerY).coerceIn(-1f, 1f) * maxPullPx
                                moveJob?.cancel()
                                moveJob = scope.launch {
                                    offsetXAnim.snapTo(dx)
                                    offsetYAnim.snapTo(dy)
                                }
                            }
                        } else if (event.type == PointerEventType.Release || event.type == PointerEventType.Exit) {
                            break
                        }
                        if (event.changes.all { !it.pressed }) {
                            break
                        }
                    }
                } finally {
                    downJob.cancel()
                    moveJob?.cancel()
                    latestOnPressedChanged(false)
                    scope.launch {
                        launch {
                            scaleAnim.animateTo(
                                1f,
                                spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        launch {
                            offsetXAnim.animateTo(0f, spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium))
                        }
                        launch {
                            offsetYAnim.animateTo(0f, spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium))
                        }
                    }
                }
            }
        }
        .graphicsLayer {
            scaleX = scaleAnim.value
            scaleY = scaleAnim.value
            translationX = offsetXAnim.value
            translationY = offsetYAnim.value
        }
}

/**
 * 长按指定时长（默认 1500ms = 1.5 秒，无进度条）后直接激活自由拖动：
 * - 务必放置在 graphicsLayer(translationX/Y) 之前，确保拖动过程中局部坐标系稳定不抖动；
 * - immediateMode = true 时（例如从侧边栏进入首页排版模式），短按 120ms 即可直接拖动；
 * - 拖动激活前不消费事件，不干扰正常点击和滚动。
 */
fun Modifier.longHoldDraggable(
    key: Any,
    holdDurationMs: Long = 1500L,
    immediateMode: Boolean = false,
    onDragStart: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestImmediate by rememberUpdatedState(immediateMode)

    this.pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startPos = down.position
            val cancelSlop = maxOf(viewConfiguration.touchSlop, 28f)
            var isDragging = false

            val triggerDelay = if (latestImmediate) 120L else holdDurationMs
            val holdJob: Job = scope.launch {
                delay(triggerDelay)
                isDragging = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                latestOnDragStart()
            }

            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed || event.type == PointerEventType.Release || event.type == PointerEventType.Exit) {
                        break
                    }
                    if (event.type == PointerEventType.Move) {
                        if (isDragging) {
                            val delta = change.position - change.previousPosition
                            change.consume()
                            latestOnDrag(delta.x, delta.y)
                        } else {
                            val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                            if (dist > cancelSlop) {
                                holdJob.cancel()
                                break
                            }
                        }
                    }
                }
            } finally {
                holdJob.cancel()
                if (isDragging) {
                    latestOnDragEnd()
                }
            }
        }
    }
}

/**
 * 原生新拟态（Neumorphism）双层柔光投影：
 * 左上微白高光 + 右下柔暗投影；Paint 与 BlurMaskFilter 已缓存，绘制期零 GC 分配。
 */
fun Modifier.neumorphicSurface(
    isDarkTheme: Boolean,
    cornerRadius: Dp = 16.dp,
    lightOffset: Dp = 4.dp,
    darkOffset: Dp = 5.dp,
    blurRadius: Dp = 9.dp
): Modifier = composed {
    val palette = AppPalette.of(isDarkTheme)
    val density = LocalDensity.current
    val lightShadowColor = palette.neuLightShadow
    val darkShadowColor = palette.neuDarkShadow
    val blurPx = with(density) { blurRadius.toPx() }

    val lightPaint = remember(lightShadowColor, blurPx) {
        Paint().apply {
            asFrameworkPaint().apply {
                isAntiAlias = true
                color = lightShadowColor.toArgb()
                if (blurPx > 0f) {
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
            }
        }
    }

    val darkPaint = remember(darkShadowColor, blurPx) {
        Paint().apply {
            asFrameworkPaint().apply {
                isAntiAlias = true
                color = darkShadowColor.toArgb()
                if (blurPx > 0f) {
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
            }
        }
    }

    this.drawBehind {
        val cornerPx = cornerRadius.toPx()
        val lightOffsetPx = lightOffset.toPx()
        val darkOffsetPx = darkOffset.toPx()

        drawIntoCanvas { canvas ->
            canvas.drawRoundRect(
                left = -lightOffsetPx,
                top = -lightOffsetPx,
                right = size.width - lightOffsetPx,
                bottom = size.height - lightOffsetPx,
                radiusX = cornerPx,
                radiusY = cornerPx,
                paint = lightPaint
            )
            canvas.drawRoundRect(
                left = darkOffsetPx,
                top = darkOffsetPx,
                right = size.width + darkOffsetPx,
                bottom = size.height + darkOffsetPx,
                radiusX = cornerPx,
                radiusY = cornerPx,
                paint = darkPaint
            )
        }
    }
}

/**
 * 2. Velocity-driven Deformation：
 * 根据拖拽/滑动速度产生轻柔液态拉伸形变，停止后弹簧复原。
 */
fun Modifier.velocityDeform(velocityFactor: Float): Modifier = composed {
    val targetStretch = velocityFactor.coerceIn(-0.045f, 0.045f)
    val animatedStretch by animateFloatAsState(
        targetValue = targetStretch,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "velocity_deform"
    )
    this.graphicsLayer {
        scaleX = 1f + abs(animatedStretch)
        scaleY = 1f - abs(animatedStretch) * 0.42f
    }
}

/**
 * 4. Center-focus Scaling：
 * 选中或居中项柔焦放大并提亮，相邻项自然微缩退后。
 */
fun Modifier.centerFocusScale(
    isFocused: Boolean,
    focusedScale: Float = 1.05f,
    unfocusedScale: Float = 0.94f
): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (isFocused) focusedScale else unfocusedScale,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "center_focus_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0.78f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "center_focus_alpha"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

/**
 * 8. Collision and Spring Response：
 * 当网格中某个卡片被按压时，邻近卡片产生微弱物理让位与弹性回弹。
 */
@Composable
fun rememberCollisionOffset(
    itemIndex: Int,
    pressedIndex: Int?,
    columns: Int = 2,
    pushDp: Dp = 3.dp
): IntOffset {
    val targetX: Dp
    val targetY: Dp

    if (pressedIndex == null || pressedIndex == itemIndex) {
        targetX = 0.dp
        targetY = 0.dp
    } else {
        val pRow = pressedIndex / columns
        val pCol = pressedIndex % columns
        val iRow = itemIndex / columns
        val iCol = itemIndex % columns
        val rowDiff = iRow - pRow
        val colDiff = iCol - pCol

        if (abs(rowDiff) <= 1 && abs(colDiff) <= 1) {
            targetX = when {
                colDiff > 0 -> pushDp
                colDiff < 0 -> -pushDp
                else -> 0.dp
            }
            targetY = when {
                rowDiff > 0 -> pushDp
                rowDiff < 0 -> -pushDp
                else -> 0.dp
            }
        } else {
            targetX = 0.dp
            targetY = 0.dp
        }
    }

    val animX by animateDpAsState(
        targetValue = targetX,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium),
        label = "collision_x"
    )
    val animY by animateDpAsState(
        targetValue = targetY,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium),
        label = "collision_y"
    )
    val density = LocalDensity.current
    return with(density) { IntOffset(animX.toPx().roundToInt(), animY.toPx().roundToInt()) }
}

/**
 * 5. Liquid Tab Indicator：
 * 前沿与后沿采用不同刚度的弹簧，切换时呈现液滴拉伸并弹性汇合的指示器效果。
 */
@Composable
fun LiquidSegmentedTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    isDarkTheme: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = AppPalette.of(isDarkTheme)
    val count = tabs.size.coerceAtLeast(1)

    val startFraction = remember { Animatable(selectedIndex.toFloat()) }
    val endFraction = remember { Animatable((selectedIndex + 1).toFloat()) }
    var previousIndex by remember { mutableStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex) {
        val movingRight = selectedIndex >= previousIndex
        previousIndex = selectedIndex
        val targetStart = selectedIndex.toFloat()
        val targetEnd = (selectedIndex + 1).toFloat()

        if (movingRight) {
            launch {
                endFraction.animateTo(targetEnd, spring(dampingRatio = 0.65f, stiffness = 520f))
            }
            launch {
                startFraction.animateTo(targetStart, spring(dampingRatio = 0.72f, stiffness = 270f))
            }
        } else {
            launch {
                startFraction.animateTo(targetStart, spring(dampingRatio = 0.65f, stiffness = 520f))
            }
            launch {
                endFraction.animateTo(targetEnd, spring(dampingRatio = 0.72f, stiffness = 270f))
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.cardBg,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .neumorphicSurface(isDarkTheme = isDarkTheme, cornerRadius = 14.dp, lightOffset = 2.dp, darkOffset = 3.dp, blurRadius = 6.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val slotWidth = maxWidth / count
            val leftDp = slotWidth * startFraction.value
            val widthDp = (slotWidth * (endFraction.value - startFraction.value)).coerceAtLeast(slotWidth * 0.4f)

            Box(
                modifier = Modifier
                    .offset(x = leftDp)
                    .width(widthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accentBlue)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, label ->
                    val selected = index == selectedIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { onSelect(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else palette.secondaryText
                        )
                    }
                }
            }
        }
    }
}
