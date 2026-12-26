package com.vjashwin.tripsync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt

/** Black or white, whichever is easier to read on [background]. */
fun readableOn(background: Color): Color {
    val luminance = background.luminance()
    val withWhite = 1.05f / (luminance + 0.05f)
    val withBlack = (luminance + 0.05f) / 0.05f
    return if (withWhite >= withBlack) Color.White else Color.Black
}

/** A member's colour and initial. Screen readers skip it: the name is always next to it. */
@Composable
fun MemberAvatar(name: String, color: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val fill = Color(color.toColorInt())
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // Some member colours almost disappear on a dark background.
    val ring = if (dark) Color.White.copy(alpha = 0.7f) else Color.Transparent
    Box(
        modifier = modifier
            .size(size)
            .background(fill, CircleShape)
            .border(1.5.dp, ring, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Initial(name, readableOn(fill), size)
    }
}

@Composable
internal fun Initial(name: String, color: Color, size: Dp) {
    // Ignores the font setting: the letter follows the circle, so it never outgrows it.
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density)) {
        Text(
            text = name.trim().take(1).uppercase(),
            color = color,
            fontSize = (size.value * 0.45f).sp,
            lineHeight = (size.value * 0.55f).sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
