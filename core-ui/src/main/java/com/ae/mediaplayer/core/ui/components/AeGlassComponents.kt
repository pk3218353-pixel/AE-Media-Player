package com.ae.mediaplayer.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ae.mediaplayer.core.ui.theme.AeColors

/**
 * Reusable frosted-glass card matching AEFiles / AELauncherClean aesthetics.
 * Supports smooth D-pad focus scaling and border glow for Android TV.
 */
@Composable
fun AeGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    backgroundColor: Color = AeColors.SurfaceGlass,
    borderColor: Color = AeColors.BorderGlass,
    borderWidth: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) 1.03f else 1f, label = "glassFocusScale")

    val baseModifier = modifier
        .scale(scale)
        .clip(shape)
        .background(if (isFocused) AeColors.SurfaceGlassElevated else backgroundColor)
        .border(
            BorderStroke(
                width = if (isFocused) 2.dp else borderWidth,
                color = if (isFocused) AeColors.BorderFocus else borderColor
            ),
            shape = shape
        )

    val interactiveModifier = if (onClick != null) {
        baseModifier
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    } else {
        baseModifier
    }

    Box(
        modifier = interactiveModifier.padding(contentPadding),
        content = content
    )
}

/**
 * Lightweight D-pad focus ring modifier for TV remote navigation on icon buttons & chips.
 */
fun Modifier.aeTvFocusable(
    shape: Shape = RoundedCornerShape(12.dp),
    focusColor: Color = AeColors.BorderFocus
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "tvFocusScale")
    this
        .scale(scale)
        .onFocusChanged { focused = it.isFocused }
        .border(
            width = if (focused) 2.dp else 0.dp,
            color = if (focused) focusColor else Color.Transparent,
            shape = shape
        )
}
