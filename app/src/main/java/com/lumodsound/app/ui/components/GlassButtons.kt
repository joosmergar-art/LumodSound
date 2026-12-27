package com.lumodsound.app.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlin.math.roundToInt

/** Negro translúcido: el mismo cristal ahumado del menú de los tres puntitos. */
private val GlassTint = Color(0x8C111113)
private val GlassBorder = Color.White.copy(alpha = 0.14f)

/**
 * La foto de fondo de una cabecera (para que los botones de cristal difuminen lo que tienen detrás).
 * [heroPos] es la posición en pantalla de la esquina de la cabecera y [heroSize] su tamaño en píxeles.
 */
class HeroBackdrop(
    val url: String?,
    val heroPos: State<Offset>,
    val heroSize: State<IntSize>
)

val LocalHeroBackdrop = compositionLocalOf<HeroBackdrop?> { null }

/**
 * Superficie de cristal ahumado: negro translúcido con borde fino. Si hay una [HeroBackdrop] a la vista (Android 12+),
 * dibuja dentro la misma foto desenfocada y alineada con la de la cabecera, así que el desenfoque es real.
 * Se encoge un poco al pulsarla.
 */
@Composable
fun GlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = LocalHeroBackdrop.current
    var myPos by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    Box(
        modifier
            .onGloballyPositioned { myPos = it.positionInRoot() }
            .pressClickable(onClick)
            .clip(shape)
            .border(0.6.dp, GlassBorder, shape),
        contentAlignment = Alignment.Center
    ) {
        if (backdrop?.url != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdrop.heroSize.value.width > 0) {
            Box(Modifier.matchParentSize().clipToBounds()) {
                val size = backdrop.heroSize.value
                AsyncImage(
                    model = backdrop.url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .size(
                            with(density) { size.width.toDp() },
                            with(density) { size.height.toDp() }
                        )
                        .offset {
                            val d = backdrop.heroPos.value - myPos
                            IntOffset(d.x.roundToInt(), d.y.roundToInt())
                        }
                        .blur(26.dp, BlurredEdgeTreatment.Unbounded)
                )
            }
        }
        Box(Modifier.matchParentSize().background(GlassTint))
        content()
    }
}

/** Botón redondo de cristal con un icono (atrás, aleatorio...). */
@Composable
fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    onClick: () -> Unit
) {
    GlassSurface(CircleShape, modifier.size(size), onClick) {
        Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(size * 0.5f))
    }
}

/** Botón alargado de cristal con icono y texto (Reproducir). */
@Composable
fun GlassPillButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    GlassSurface(CircleShape, modifier, onClick) {
        Row(
            Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
