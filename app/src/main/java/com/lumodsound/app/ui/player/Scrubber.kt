package com.lumodsound.app.ui.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

/**
 * Barra de progreso: 4dp en reposo sin thumb visible,
 * y se engrosa suavemente a 8dp cuando el usuario la toca o arrastra.
 */
@Composable
fun Scrubber(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.22f)
) {
    val onChange by rememberUpdatedState(onValueChange)
    val onFinish by rememberUpdatedState(onValueChangeFinished)
    var dragging by remember { mutableStateOf(false) }
    var widthPx by remember { mutableFloatStateOf(1f) }

    val thickness by animateDpAsState(
        targetValue = if (dragging) 8.dp else 4.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "scrubberThickness"
    )

    Box(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        dragging = true
                        onChange((offset.x / widthPx).coerceIn(0f, 1f))
                        tryAwaitRelease()
                        dragging = false
                        onFinish()
                    }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        onChange((offset.x / widthPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = {
                        dragging = false
                        onFinish()
                    },
                    onDragCancel = {
                        dragging = false
                        onFinish()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onChange((change.position.x / widthPx).coerceIn(0f, 1f))
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(thickness)
        ) {
            val radius = CornerRadius(size.height / 2f)
            drawRoundRect(trackColor, cornerRadius = radius)
            drawRoundRect(
                color = if (dragging) activeColor else activeColor.copy(alpha = 0.90f),
                size = Size(size.width * value.coerceIn(0f, 1f), size.height),
                cornerRadius = radius
            )
        }
    }
}
