package com.lumodsound.app.ui.player

import com.lumodsound.app.tr
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.lumodsound.app.R
import com.lumodsound.app.data.Track
import com.lumodsound.app.data.cleanArtist
import com.lumodsound.app.data.cleanTitle
import com.lumodsound.app.ui.components.GlassCircleButton
import com.lumodsound.app.ui.components.GlassSurface
import com.lumodsound.app.ui.components.HeroBackdrop
import com.lumodsound.app.ui.components.LocalHeroBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/** Máximo de líneas de la letra que se pueden meter en una tarjeta. */
internal const val MaxShareLines = 4

// La tarjeta se diseña siempre a 360 dp de ancho y con altura dinámica según su contenido. La vista previa la escala a la pantalla y
// la imagen que se comparte se dibuja aparte a densidad 3, es decir, 1080 px de ancho: misma tarjeta, más nitidez.
private val CardDesignWidth = 360.dp
private val CardPaddingH = 24.dp
private val CardPaddingV = 28.dp
private val CardSectionGap = 24.dp
private val CardCorner = 20.dp
private const val ExportDensity = 3f

private val InkDark = Color(0xFF111111)
private val EditorBg = Color(0xFF0B0B0D)

private enum class CardStyle(private val es: String, private val en: String) {
    Dominant("Color de la portada", "Cover color"),
    Dark("Negro", "Black"),
    Light("Blanco", "White"),
    Gradient("Degradado", "Gradient");

    val label: String get() = tr(es, en)
}

/** Carátula ya descargada y los colores que se sacan de ella para los fondos de la tarjeta. */
@Immutable
private class CoverStyleData(
    val cover: ImageBitmap?,
    val dominant: Color,
    val gradientStart: Color,
    val gradientEnd: Color
)

private val FallbackCover = CoverStyleData(
    cover = null,
    dominant = Color(0xFF2C2C30),
    gradientStart = Color(0xFF5B5BD6),
    gradientEnd = Color(0xFF1E1B4B)
)

// ───────────────────────────── Editor (pantalla de vista previa) ─────────────────────────────

/**
 * Editor de la tarjeta: vista previa de la tarjeta, selector de fondo y botón Compartir.
 * [lines] son las líneas elegidas, ya en orden.
 */
@Composable
fun LyricShareDialog(track: Track, lines: List<String>, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        LyricShareEditor(track, lines, onDismiss)
    }
}

@Composable
private fun LyricShareEditor(track: Track, lines: List<String>, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val screenDensity = LocalDensity.current

    val coverState by rememberCoverStyle(track)
    val data = coverState
    var style by remember { mutableStateOf(CardStyle.Dominant) }
    var sharing by remember { mutableStateOf(false) }
    val layer = rememberGraphicsLayer()

    val artist = remember(track.id) { cleanArtist(track.artist) }
    val title = remember(track.id) { cleanTitle(track.title, artist) }

    // La marca de agua se puede quitar; se recuerda la elección
    val prefs = remember { context.getSharedPreferences("lyric_card", Context.MODE_PRIVATE) }
    var showWatermark by remember { mutableStateOf(prefs.getBoolean("watermark", true)) }

    // Fondo: la carátula desenfocada. Los botones de cristal de la app dibujan esta misma foto desenfocada
    // y alineada con ella (HeroBackdrop), así que el desenfoque de los botones es real.
    val heroPos = remember { mutableStateOf(Offset.Zero) }
    val heroSize = remember { mutableStateOf(IntSize.Zero) }
    val backdrop = remember(track.id) { HeroBackdrop(track.artwork(200), heroPos, heroSize) }

    val doShare: () -> Unit = {
        if (data != null && !sharing) {
            scope.launch {
                sharing = true
                try {
                    val bitmap = layer.toImageBitmap().asAndroidBitmap()
                    shareLyricCard(context, bitmap)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, tr("No se pudo crear la imagen", "Couldn't create the image"), Toast.LENGTH_SHORT).show()
                } finally {
                    sharing = false
                }
            }
        }
    }

    CompositionLocalProvider(LocalHeroBackdrop provides backdrop) {
        Box(
            Modifier
                .fillMaxSize()
                .background(EditorBg)
                .onSizeChanged { heroSize.value = it }
        ) {
            AsyncImage(
                model = backdrop.url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize().blur(26.dp, BlurredEdgeTreatment.Unbounded)
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))

            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleButton(Icons.Rounded.Close, tr("Cerrar", "Close"), onClick = onClose)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        tr("Tarjeta de letra", "Lyric card"),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Vista previa: la tarjeta a su tamaño de diseño, escalada para caber en el hueco
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (data == null) {
                        CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp, color = Color.White)
                    } else {
                        // fontScale 1: el ajuste de tamaño de letra del sistema no debe cambiar la tarjeta
                        CompositionLocalProvider(LocalDensity provides Density(screenDensity.density, 1f)) {
                            LyricCard(
                                title = title,
                                artist = artist,
                                lines = lines,
                                data = data,
                                style = style,
                                showWatermark = showWatermark,
                                modifier = Modifier.fitInto(CardDesignWidth)
                            )
                        }
                    }
                }

                // Interruptor de la marca de agua
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    GlassSurface(
                        shape = CircleShape,
                        onClick = {
                            showWatermark = !showWatermark
                            prefs.edit().putBoolean("watermark", showWatermark).apply()
                        }
                    ) {
                        Row(
                            Modifier.padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("Marca de agua", "Watermark"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = showWatermark,
                                onCheckedChange = null, // lo gestiona el toque en toda la pastilla
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF121214),
                                    checkedTrackColor = Color.White,
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
                                    uncheckedBorderColor = Color.Transparent
                                )
                            )
                        }
                    }
                }

                // Selector de fondo
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (s in CardStyle.values()) {
                        StyleDot(s, data ?: FallbackCover, selected = s == style) { style = s }
                    }
                }

                Button(
                    onClick = doShare,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFFFFFF),
                        contentColor = Color(0xFF000000),
                        disabledContainerColor = Color(0xFFFFFFFF),
                        disabledContentColor = Color(0xFF000000)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 28.dp)
                        .height(54.dp)
                ) {
                    Icon(
                        Icons.Outlined.Share,
                        contentDescription = null,
                        tint = Color(0xFF000000),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (sharing) tr("Creando imagen…", "Creating image…") else tr("Compartir", "Share"),
                        color = Color(0xFF000000),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Copia de la tarjeta para exportar: fuera de pantalla, a 360 dp x densidad 3 = 1080 px de ancho.
            // Es la misma composable que la vista previa, así que lo que se ve es lo que se comparte.
            // Solo se captura esto: nada del editor (botones, selector) entra en la imagen.
            if (data != null) {
                Box(Modifier.offscreen()) {
                    CompositionLocalProvider(LocalDensity provides Density(ExportDensity, 1f)) {
                        LyricCard(
                            title = title,
                            artist = artist,
                            lines = lines,
                            data = data,
                            style = style,
                            showWatermark = showWatermark,
                            modifier = Modifier
                                .fixedDesignSize(CardDesignWidth)
                                .drawWithContent {
                                    layer.record { this@drawWithContent.drawContent() }
                                    drawLayer(layer)
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleDot(style: CardStyle, data: CoverStyleData, selected: Boolean, onClick: () -> Unit) {
    val fill: Brush = when (style) {
        CardStyle.Dominant -> SolidColor(data.dominant)
        CardStyle.Dark -> SolidColor(Color(0xFF121212))
        CardStyle.Light -> SolidColor(Color(0xFFF5F5F7))
        CardStyle.Gradient -> Brush.linearGradient(listOf(gradientTone(data.gradientStart), gradientTone(data.gradientEnd)))
    }
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = style.label }
            .then(if (selected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
            .padding(5.dp)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(fill)
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
        )
    }
}

// ───────────────────────────── La tarjeta ─────────────────────────────

@Composable
private fun LyricCard(
    title: String,
    artist: String,
    lines: List<String>,
    data: CoverStyleData,
    style: CardStyle,
    showWatermark: Boolean,
    modifier: Modifier = Modifier
) {
    val background: Brush
    val ink: Color
    when (style) {
        CardStyle.Dominant -> {
            background = SolidColor(data.dominant)
            ink = readableOn(data.dominant)
        }
        CardStyle.Dark -> {
            background = SolidColor(Color(0xFF121212))
            ink = Color.White
        }
        CardStyle.Light -> {
            background = SolidColor(Color(0xFFF5F5F7))
            ink = InkDark
        }
        CardStyle.Gradient -> {
            // Tonos oscurecidos (capa negra al 25 %) y texto blanco puro con sombra sutil: máximo contraste en Stories
            background = Brush.linearGradient(
                colors = listOf(gradientTone(data.gradientStart), gradientTone(data.gradientEnd)),
                start = Offset.Zero,
                end = Offset.Infinite
            )
            ink = Color(0xFFFFFFFF)
        }
    }
    val onInk = if (ink == Color.White) Color(0xFF121212) else Color.White
    // Sombra muy sutil solo en el degradado
    val textStyle = if (style == CardStyle.Gradient) {
        TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.25f), offset = Offset(0f, 2f), blurRadius = 6f))
    } else {
        TextStyle.Default
    }
    val lyricSize = if (lines.sumOf { it.length } > 110) 22.sp else 24.sp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .clip(RoundedCornerShape(CardCorner))
            .background(background)
            .padding(horizontal = CardPaddingH, vertical = CardPaddingV),
        verticalArrangement = Arrangement.spacedBy(CardSectionGap)
    ) {
        // Arriba: carátula + título y artista
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ink.copy(alpha = 0.12f))
            ) {
                data.cover?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = ink,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = textStyle
                )
                Text(
                    artist,
                    color = ink.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = textStyle
                )
            }
        }

        // Centro: las líneas elegidas
        Text(
            text = lines.joinToString("\n"),
            color = ink,
            fontSize = lyricSize,
            lineHeight = 32.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Start,
            style = textStyle,
            modifier = Modifier.fillMaxWidth()
        )

        // Abajo: marca de agua discreta (si se quita, la tarjeta simplemente termina tras la letra)
        if (showWatermark) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(ink.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = onInk, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.app_name),
                    color = ink.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    style = textStyle
                )
            }
        }
    }
}

/** Oscurece un tono del degradado con una capa negra al 25 %. */
private fun gradientTone(c: Color): Color = lerp(c, Color.Black, 0.25f)

/** Texto negro o blanco, el que más contraste dé sobre [bg] (con un pequeño sesgo hacia el blanco). */
private fun readableOn(bg: Color): Color {
    val l = bg.luminance()
    val whiteContrast = 1.05f / (l + 0.05f)
    val blackContrast = (l + 0.05f) / 0.056f
    return if (blackContrast > whiteContrast * 1.3f) InkDark else Color.White
}

// ───────────────────────────── Medidas y colocación ─────────────────────────────

/** Mide la tarjeta a su ancho de diseño (alto según el contenido) y la escala (sin deformarla) para que quepa en el espacio disponible. */
private fun Modifier.fitInto(designWidth: Dp): Modifier = layout { measurable, constraints ->
    val w = designWidth.roundToPx()
    val p = measurable.measure(
        Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = Constraints.Infinity)
    )
    val availW = if (constraints.hasBoundedWidth) constraints.maxWidth else p.width
    val availH = if (constraints.hasBoundedHeight) constraints.maxHeight else p.height
    val s = min(availW.toFloat() / p.width, availH.toFloat() / p.height).coerceAtMost(1.3f)
    layout((p.width * s).roundToInt(), (p.height * s).roundToInt()) {
        p.placeWithLayer(0, 0) {
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** Ancho fijo de diseño y alto dinámico, sin escalar. */
private fun Modifier.fixedDesignSize(designWidth: Dp): Modifier = layout { measurable, _ ->
    val w = designWidth.roundToPx()
    val p = measurable.measure(
        Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = Constraints.Infinity)
    )
    layout(p.width, p.height) { p.place(0, 0) }
}

/** Ocupa 0x0 y coloca su contenido muy lejos a la izquierda de la pantalla: se dibuja, pero no se ve. */
private fun Modifier.offscreen(): Modifier = layout { measurable, _ ->
    val p = measurable.measure(Constraints())
    layout(0, 0) { p.place(-30_000, 0) }
}

// ───────────────────────────── Colores de la carátula ─────────────────────────────

@Composable
private fun rememberCoverStyle(track: Track): State<CoverStyleData?> {
    val context = LocalContext.current
    return produceState<CoverStyleData?>(initialValue = null, track.id) {
        value = loadCoverStyle(context, track.artwork(600))
    }
}

private suspend fun loadCoverStyle(context: Context, url: String?): CoverStyleData {
    if (url == null) return FallbackCover
    return try {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(600)
            .allowHardware(false) // Palette necesita leer los píxeles
            .build()
        val bitmap = (context.imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
            ?: return FallbackCover
        withContext(Dispatchers.Default) {
            val p = Palette.from(bitmap).maximumColorCount(24).generate()
            val dominant = Color(p.getDominantColor(FallbackCover.dominant.toArgb()))
            val start = Color(p.getVibrantColor(dominant.toArgb()))
            var end = Color(p.getDarkVibrantColor(p.getDarkMutedColor(darken(start, 0.5f).toArgb())))
            // Portada casi monocroma: sin contraste entre extremos no se notaría el degradado
            if (ColorUtils.calculateContrast(start.toArgb(), end.toArgb()) < 1.3) end = darken(start, 0.45f)
            CoverStyleData(bitmap.asImageBitmap(), dominant, start, end)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FallbackCover
    }
}

private fun darken(c: Color, factor: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(c.toArgb(), hsl)
    hsl[2] = (hsl[2] * factor).coerceIn(0f, 1f)
    return Color(ColorUtils.HSLToColor(hsl))
}

// ───────────────────────────── Guardar PNG y compartir ─────────────────────────────

/** Guarda [bitmap] como PNG en la caché de la app y abre el selector nativo de Android para compartirlo. */
private suspend fun shareLyricCard(context: Context, bitmap: Bitmap) {
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        // Las tarjetas anteriores ya no hacen falta
        dir.listFiles()?.forEach { if (it.name.startsWith("letra_")) it.delete() }
        val file = File(dir, "letra_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(tr("Letra", "Lyrics"), uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, tr("Compartir letra", "Share lyrics")).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}
