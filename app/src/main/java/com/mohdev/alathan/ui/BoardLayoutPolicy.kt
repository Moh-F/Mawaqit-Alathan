// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import kotlin.math.floor

/** Geometry in logical dp only: measured display space, never a hard-coded screen resolution. */
internal object BoardLayoutPolicy {
    fun margin(width: Float, height: Float, requested: Int, compact: Boolean): Float =
        (if (compact) 16f else requested.coerceIn(0, 200).toFloat())
            .coerceAtMost((minOf(width, height) * .14f).coerceAtLeast(0f))

    /** Preserve Android fontScale separately; zoom only the board, not the controls. */
    fun zoom(width: Float, height: Float, compact: Boolean, percent: Int): Float {
        val auto = if (compact) 1f else minOf(width / 1280f, height / 720f).coerceIn(.50f, 1.40f)
        return auto * percent.coerceIn(60, 160) / 100f
    }

    /** Explicit landscape rows; every card receives a finite share of available height. */
    fun tvColumns(count: Int, mode: String): Int = when (mode) {
        "column" -> 1
        "grid" -> minOf(3, count.coerceAtLeast(1))
        else -> count.coerceAtLeast(1)
    }

    fun gap(requested: Int, width: Float): Float =
        requested.coerceIn(0, 80).toFloat().coerceAtMost((width / 12f).coerceAtLeast(0f))

    fun columns(width: Float, count: Int, mode: String, compact: Boolean, gap: Float, fontScale: Float): Int {
        if (count < 1 || mode == "column") return 1
        val minimum = (if (compact) 92f else 122f) * fontScale.coerceAtLeast(1f)
        val fitting = floor((width + gap) / (minimum + gap)).toInt().coerceAtLeast(1)
        val preferred = if (compact || mode == "grid") minOf(3, count) else count
        return minOf(preferred, fitting)
    }

    fun tileWidth(width: Float, columns: Int, gap: Float): Float =
        ((width - (columns.coerceAtLeast(1) - 1) * gap) / columns.coerceAtLeast(1)).coerceAtLeast(0f)

    fun tilePadding(width: Float, requested: Int): Float =
        requested.coerceIn(0, 80).toFloat().coerceAtMost(width * .12f)

    fun occasionsAtTop(position: String, compact: Boolean): Boolean =
        position == "header" || (position == "auto" && !compact)

    // Side pills show today's sunrise. If tomorrow's rows are displayed, keep its sunrise tile.
    fun sunriseTileVisible(position: String, tomorrow: Boolean): Boolean = position == "cards" || tomorrow
}
