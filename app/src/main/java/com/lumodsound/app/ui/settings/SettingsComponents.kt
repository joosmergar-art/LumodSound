package com.lumodsound.app.ui.settings

import com.lumodsound.app.LanguageMode
import com.lumodsound.app.tr
import com.lumodsound.app.data.AudioCache
import com.lumodsound.app.ui.theme.ThemeMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import com.lumodsound.app.ui.theme.LocalLumodSoundExtras
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lumodsound.app.ui.components.GlassCircleButton
import com.lumodsound.app.ui.components.HeroBackdrop
import com.lumodsound.app.ui.components.LocalHeroBackdrop
import com.lumodsound.app.ui.components.fadeSlideIn
import com.lumodsound.app.ui.components.pressClickable
import com.lumodsound.app.ui.theme.AccentRed

/** Fondo de las tarjetas agrupadas (el gris de las listas de iOS, oscuro o claro según el tema). */
internal val GroupColor: Color
    @Composable get() = LocalLumodSoundExtras.current.group
internal val SeparatorColor: Color
    @Composable get() = LocalLumodSoundExtras.current.separator
internal val SpotifyGreen = Color(0xFF1DB954)

/**
 * Pantalla de configuración: cabecera grande con la carátula que suena muy desenfocada,
 * título grande que al bajar pasa a una barra compacta, y botón de atrás de cristal que difumina la foto
 * de la cabecera (el mismo efecto del álbum y el artista).
 */
@Composable
fun SettingsScaffold(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    onBack: () -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val heroPos = remember { mutableStateOf(Offset.Zero) }
    val heroSize = remember { mutableStateOf(IntSize.Zero) }
    val backdrop = remember(coverUrl) { HeroBackdrop(coverUrl, heroPos, heroSize) }
    val listState = rememberLazyListState()
    val bg = MaterialTheme.colorScheme.background

    // La barra compacta aparece cuando el título grande ya salió de la pantalla
    val barAlpha by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else ((listState.firstVisibleItemScrollOffset / 260f - 0.55f) / 0.45f).coerceIn(0f, 1f)
        }
    }

    CompositionLocalProvider(LocalHeroBackdrop provides backdrop) {
        Box(modifier.fillMaxSize().background(bg)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding + 32.dp)
            ) {
                item(key = "hero") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned {
                                heroPos.value = it.positionInRoot()
                                heroSize.value = it.size
                            }
                    ) {
                        Box(Modifier.matchParentSize().clipToBounds()) {
                            if (coverUrl != null) {
                                val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                                AsyncImage(
                                    model = coverUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    alpha = if (canBlur) 0.9f else 0.4f,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (canBlur) Modifier.blur(48.dp, BlurredEdgeTreatment.Unbounded) else Modifier)
                                )
                            } else {
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.linearGradient(
                                            listOf(AccentRed.copy(alpha = 0.85f), Color(0xFF3A0A12))
                                        )
                                    )
                                )
                            }
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.25f),
                                        0.7f to bg.copy(alpha = 0.6f),
                                        1f to bg
                                    )
                                )
                            )
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(start = 20.dp, end = 20.dp, top = 118.dp, bottom = 12.dp)
                                .fadeSlideIn()
                        ) {
                            Text(
                                title,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitle != null) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    subtitle,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                item(key = "content") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), content = content)
                }
            }

            // Barra compacta (título centrado) que aparece al bajar
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = barAlpha }
                    .background(bg.copy(alpha = 0.9f))
                    .statusBarsPadding()
                    .height(66.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 72.dp)
                )
            }

            GlassCircleButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = tr("Atrás", "Back"),
                modifier = Modifier.statusBarsPadding().padding(12.dp),
                size = 42.dp,
                onClick = onBack
            )
        }
    }
}

/** Grupo de filas en una tarjeta redondeada, con título pequeño arriba y nota al pie opcionales. */
@Composable
fun SettingsGroup(
    title: String? = null,
    footer: String? = null,
    delayMs: Int = 0,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 22.dp).fadeSlideIn(delayMs)) {
        if (title != null) {
            Text(
                title.uppercase(),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, bottom = 7.dp)
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(GroupColor),
            content = content
        )
        if (footer != null) {
            Text(
                footer,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp)
            )
        }
    }
}

/** Línea fina entre filas, empezando después del icono. */
@Composable
fun GroupDivider(inset: Boolean = true) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = if (inset) 58.dp else 16.dp)
            .height(0.5.dp)
            .background(SeparatorColor)
    )
}

/** Cuadrito de color con un icono blanco, como los de los Ajustes de iOS. */
@Composable
fun IconTile(icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/** Fila de la lista: icono, título, valor a la derecha y flecha si se puede abrir. */
@Composable
fun SettingsRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String? = null,
    destructive: Boolean = false,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        if (pressed && onClick != null) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f) else Color.Transparent,
        tween(120),
        label = "rowPress"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(rowBg)
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(14.dp))
        Text(
            title,
            fontSize = 17.sp,
            color = if (destructive) AccentRed else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                value,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.2f, fill = false)
            )
        }
        if (chevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Fila con interruptor. */
@Composable
fun SettingsToggleRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(14.dp))
        Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        LumodSwitch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

/** Interruptor al estilo iOS: la bolita se estira al pulsarla y se mueve con resorte; el riel cambia de color. */
@Composable
fun LumodSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rail by animateColorAsState(if (checked) AccentRed else LocalLumodSoundExtras.current.switchOff, tween(240), label = "swRail")
    val thumbW = if (pressed) 31.dp else 27.dp
    val width by animateDpAsState(thumbW, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "swW")
    val x by animateDpAsState(
        if (checked) 47.dp - thumbW else 0.dp,
        spring(0.7f, Spring.StiffnessMediumLow),
        label = "swX"
    )
    Box(
        Modifier
            .size(51.dp, 31.dp)
            .clip(CircleShape)
            .background(rail)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch
            ) { onCheckedChange(!checked) }
            .padding(2.dp)
    ) {
        Box(
            Modifier
                .offset(x = x)
                .size(width, 27.dp)
                .shadow(3.dp, CircleShape)
                .background(Color.White, CircleShape)
        )
    }
}

enum class ButtonKind { Filled, Tinted, Destructive }

/** Botón ancho y redondeado con rebote al pulsar. */
@Composable
fun LumodButton(
    text: String,
    kind: ButtonKind = ButtonKind.Filled,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = when (kind) {
        ButtonKind.Filled -> AccentRed
        ButtonKind.Tinted -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        ButtonKind.Destructive -> AccentRed.copy(alpha = 0.16f)
    }
    val fg = when (kind) {
        ButtonKind.Filled -> Color.White
        ButtonKind.Tinted -> MaterialTheme.colorScheme.onSurface
        ButtonKind.Destructive -> AccentRed
    }
    Box(
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .then(if (enabled) Modifier.pressClickable(onClick) else Modifier)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Selector de apariencia: Sistema / Claro / Oscuro. */
@Composable
fun ThemeSegmented(selected: ThemeMode, onSelect: (ThemeMode) -> Unit, modifier: Modifier = Modifier) =
    Segmented(ThemeMode.values().toList(), selected, { it.label }, onSelect, modifier)

/** Selector de idioma. Cada idioma se escribe en el suyo para poder reconocerlo. */
@Composable
fun LanguageSegmented(selected: LanguageMode, onSelect: (LanguageMode) -> Unit, modifier: Modifier = Modifier) =
    Segmented(
        LanguageMode.values().toList(),
        selected,
        {
            when (it) {
                LanguageMode.System -> tr("Sistema", "System")
                LanguageMode.Spanish -> "Español"
                LanguageMode.English -> "English"
            }
        },
        onSelect,
        modifier
    )

/** Selector de tres opciones, con la píldora seleccionada deslizándose entre ellas. */
@Composable
private fun <T> Segmented(
    modes: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalLumodSoundExtras.current
    val index = modes.indexOf(selected)
    val slide by animateFloatAsState(index.toFloat(), spring(0.8f, Spring.StiffnessMediumLow), label = "themeSlide")
    val shape = RoundedCornerShape(10.dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(2.dp)
    ) {
        val segment = maxWidth / modes.size
        Box(
            Modifier
                .offset(x = segment * slide)
                .width(segment)
                .fillMaxHeight()
                .shadow(2.dp, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(extras.segmentSelected)
        )
        Row(Modifier.fillMaxSize()) {
            modes.forEach { mode ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton
                        ) { onSelect(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label(mode),
                        fontSize = 14.sp,
                        fontWeight = if (mode == selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/** Selector del tamaño de la caché: 100 MB / 1 GB / Ilimitado. */
@Composable
fun CacheSizeSegmented(selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val extras = LocalLumodSoundExtras.current
    val modes = AudioCache.SIZE_OPTIONS_MB
    val index = modes.indexOf(selected).coerceAtLeast(0)
    val slide by animateFloatAsState(index.toFloat(), spring(0.8f, Spring.StiffnessMediumLow), label = "cacheSlide")
    val shape = RoundedCornerShape(10.dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(2.dp)
    ) {
        val segment = maxWidth / modes.size
        Box(
            Modifier
                .offset(x = segment * slide)
                .width(segment)
                .fillMaxHeight()
                .shadow(2.dp, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(extras.segmentSelected)
        )
        Row(Modifier.fillMaxSize()) {
            modes.forEach { mode ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton
                        ) { onSelect(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when (mode) {
                            AudioCache.UNLIMITED -> tr("Ilimitado", "Unlimited")
                            1024 -> "1 GB"
                            else -> "$mode MB"
                        },
                        fontSize = 14.sp,
                        fontWeight = if (mode == selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
