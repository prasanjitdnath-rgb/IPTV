package com.iptvsuite.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

object Palette {
    val bgTop = Color(0xFF050B1E)
    val bgBottom = Color(0xFF0A1A44)
    val barStart = Color(0xFF0A1F6E)
    val barEnd = Color(0xFF0B3AA8)
    val textPrimary = Color(0xFFFFFFFF)
    val textMuted = Color(0xFF9FB0D9)
    val cardTop = Color(0xFF123B8C)
    val cardBottom = Color(0xFF0B6BC9)
    val scrim = Color(0xE6040A1C)
}

val DefaultAccent = Color(0xFF2D7BFF)

fun parseAccent(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex.trim())) }.getOrDefault(DefaultAccent)

/** Remote-friendly card: scales up and gets a white outline when focused. */
@Composable
internal fun FocusCard(
    modifier: Modifier,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    borderColor: Color = Color.White,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, tween(160), label = "cardScale")
    val base = if (focusRequester != null) modifier.focusRequester(focusRequester) else modifier
    Box(
        base
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(if (focused) 3.dp else 0.dp, if (focused) borderColor else Color.Transparent, shape)
            .clip(shape)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
    ) {
        content(this, focused)
    }
}
