package com.lumodsound.app.ui.components

import com.lumodsound.app.tr
import androidx.compose.material3.MaterialTheme
import com.lumodsound.app.ui.theme.LocalLumodSoundExtras
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumodsound.app.data.Track

/** Mini-reproductor acoplado (glassmorphism + borde superior 0.5dp). */
@Composable
fun MiniPlayer(
    track: Track,
    isPlaying: Boolean,
    buffering: Boolean,
    onTap: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    hideArtwork: Boolean = false,
    onArtBounds: (Rect) -> Unit = {}
) {
    val artScale by animateFloatAsState(
        targetValue = if (isPlaying || hideArtwork) 1f else 0.88f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
        label = "miniArt"
    )

    val extras = LocalLumodSoundExtras.current
    val ink = MaterialTheme.colorScheme.onSurface
    LumodGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .pressClickable(onTap),
        tintColor = extras.miniTint,
        topBorderColor = extras.hairline
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(
                url = track.artwork(200),
                modifier = Modifier
                    .size(42.dp)
                    .shadow(6.dp, RoundedCornerShape(7.dp))
                    .onGloballyPositioned { onArtBounds(it.boundsInRoot()) }
                    .graphicsLayer {
                        alpha = if (hideArtwork) 0f else 1f
                        scaleX = artScale
                        scaleY = artScale
                    },
                shape = RoundedCornerShape(7.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    track.artist,
                    fontSize = 12.sp,
                    color = ink.copy(alpha = 0.60f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    Modifier
                        .size(42.dp)
                        .pressClickable(onToggle),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.5f) + fadeIn()) togetherWith
                                (scaleOut(targetScale = 0.5f) + fadeOut())
                        },
                        label = "miniPlay"
                    ) { playing ->
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) tr("Pausar", "Pause") else tr("Reproducir", "Play"),
                            tint = ink,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    if (buffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            strokeWidth = 2.dp,
                            color = ink.copy(alpha = 0.55f)
                        )
                    }
                }
                Box(
                    Modifier
                        .size(42.dp)
                        .pressClickable(onNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.FastForward,
                        contentDescription = tr("Siguiente", "Next"),
                        tint = ink,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}
