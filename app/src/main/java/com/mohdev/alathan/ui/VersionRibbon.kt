// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.core.Settings

/** Compact end-aligned ribbon: actual measured text reserves its own height, not a clipped canvas. */
@Composable
fun VersionRibbon(label: String, modifier: Modifier = Modifier) {
    val bg = Settings.color("accentColor").copy(alpha = 0.92f)
    val fg = if (bg.luminance() > 0.5f) Color.Black else Color.White
    Text(label, modifier = modifier.background(bg, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        style = androidx.compose.material3.LocalTextStyle.current.copy(textDirection = TextDirection.Ltr))
}
