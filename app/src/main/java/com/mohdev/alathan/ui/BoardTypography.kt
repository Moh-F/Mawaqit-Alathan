// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.R
import com.mohdev.alathan.core.Settings

// Identical unmodified fonts from Mawaqit-Home's Tizen bundle; OFL notices in assets/font_licenses.
private val Tajawal = FontFamily(Font(R.font.tajawal_regular, FontWeight.Normal), Font(R.font.tajawal_bold, FontWeight.Bold))
private val Amiri = FontFamily(Font(R.font.amiri_regular, FontWeight.Normal), Font(R.font.amiri_bold, FontWeight.Bold))

internal fun boardFont(key: String): FontFamily = when (key) {
    "tajawal" -> Tajawal
    "amiri" -> Amiri
    "mono" -> FontFamily.Monospace
    else -> FontFamily.Default
}

internal fun numberFont(): FontFamily = boardFont(Settings.str("numberFont"))

/** Fit the actual shaped string (Arabic, Latin and both digit sets) to its measured width.
 * This prevents a broken or clipped prayer time on a narrow TV card or a zoomed phone.
 */
@Composable
internal fun FitBoardText(
    text: String,
    color: Color,
    size: Int,
    weight: FontWeight = FontWeight.Normal,
    family: FontFamily? = LocalTextStyle.current.fontFamily,
    textAlign: TextAlign = TextAlign.Center,
    modifier: Modifier = Modifier,
    smallTail: String = "",
    moonGlyph: String? = null,
) {
    val base = LocalTextStyle.current.copy(
        fontFamily = family, fontWeight = weight, textAlign = textAlign,
        lineHeight = TextUnit.Unspecified, letterSpacing = 0.sp,
    )
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val maxPx = constraints.maxWidth.coerceAtLeast(1)
        val maxHeightPx = constraints.maxHeight.coerceAtLeast(1)
        fun reference(value: String) = if (family == FontFamily.Monospace) value.map {
            when (it) {
                in '0'..'9' -> '8'
                in '\u0660'..'\u0669' -> '\u0668'
                else -> it
            }
        }.joinToString("") else value
        val moonIndex = moonGlyph?.let { text.indexOf(it) } ?: -1
        val moonScale = if (moonIndex >= 0) Settings.int("moonScale").coerceIn(40, 250) / 100f else 1f
        fun styled(main: String, tail: String) = buildAnnotatedString {
            append(main)
            // Measure and render the same span, including both UTF-16 units of the phase.
            if (moonIndex >= 0 && moonGlyph != null) {
                addStyle(SpanStyle(fontSize = moonScale.em), moonIndex, moonIndex + moonGlyph.length)
            }
            if (tail.isNotEmpty()) withStyle(SpanStyle(fontSize = .43.em)) { append(tail) }
        }
        val fittingReference = styled(reference(text), reference(smallTail))
        val fittedSize = remember(fittingReference, maxPx, maxHeightPx, size, base, measurer) {
            var low = 1
            var high = size.coerceAtLeast(1)
            while (low < high) {
                val mid = (low + high + 1) / 2
                val result = measurer.measure(
                    text = fittingReference, style = base.copy(fontSize = mid.sp),
                    softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = maxPx, maxHeight = maxHeightPx),
                )
                if (result.didOverflowWidth || result.didOverflowHeight) high = mid - 1 else low = mid
            }
            low
        }
        val bounds = if (moonIndex >= 0) remember(text, fittedSize, moonScale) { mutableStateOf<Rect?>(null) } else null
        val glow = if (bounds != null) Settings.int("moonGlow").coerceIn(0, 100) / 100f else 0f
        val line = Modifier.fillMaxWidth()
        val decorated = if (bounds == null || glow == 0f) line else line.drawBehind {
            // Use the shaped position, including RTL reordering. Never assume a fixed side.
            bounds.value?.let { box ->
                val radius = box.width * .86f
                if (radius > 0f) {
                    val halo = Brush.radialGradient(
                        listOf(color.copy(alpha = glow * .85f), color.copy(alpha = 0f)),
                        center = box.center, radius = radius,
                    )
                    drawCircle(halo, radius, box.center)
                }
            }
        }
        Text(styled(text, smallTail), color = color, style = base.copy(fontSize = fittedSize.sp),
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = decorated,
            onTextLayout = { layout ->
                if (bounds != null && moonIndex in layout.layoutInput.text.indices) {
                    bounds.value = layout.getBoundingBox(moonIndex)
                }
            })
    }
}
