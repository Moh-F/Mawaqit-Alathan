// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import kotlin.math.floor

/** Geometry in logical dp only: measured display space, never a hard-coded screen resolution. */
internal object BoardLayoutPolicy {
    fun eventColumns(width: Float, fontScale: Float): Int =
        floor(width / (178f * fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 3)

    fun compactFacts(width: Float, layout: String, fontScale: Float, h24: Boolean): Boolean =
        width >= 272f && width < 320f && layout == "auto" && fontScale <= 1.15f && h24

    fun headerClock(profile: BoardDisplayProfile, layout: String): Boolean =
        profile.useScrollableBoard && !profile.isLandscape && layout == "auto"

    fun splitBoard(profile: BoardDisplayProfile, width: Float, layout: String, fontScale: Float): Boolean =
        profile.useScrollableBoard && profile.isLandscape && layout == "auto" &&
            width >= 760f && fontScale <= 1.15f

    fun tightTiles(width: Float, dense: Boolean): Boolean = dense && width < 320f

    // Reserve the first viewport for prayers on narrow or short scrolling windows.
    fun prayersFirst(profile: BoardDisplayProfile, height: Float, layout: String): Boolean =
        layout == "auto" && profile.useScrollableBoard &&
            (profile.widthClass == BoardWidthClass.COMPACT || profile.widthClass == BoardWidthClass.MEDIUM || height < 900f)

    /** Only compact automatic geometry at normal board zoom/font scale receives dense defaults. */
    fun useDenseDefaults(profile: BoardDisplayProfile, viewportHeight: Float, layout: String, boardScale: Int, fontScale: Float): Boolean =
        profile.useScrollableBoard && layout == "auto" && boardScale == 100 && fontScale <= 1.15f &&
            (profile.widthClass == BoardWidthClass.COMPACT || viewportHeight < 900f)

    /** Do not overwrite any non-default requested setting. */
    fun adaptiveDefault(requested: Int, original: Int, adaptive: Int, enabled: Boolean): Int =
        if (enabled && requested == original) adaptive else requested

    /** Leave vertical room for the prayer cards while fitting the clock to the current width. */
    fun automaticClockSize(width: Float, maximum: Int): Int =
        (width * .20f).toInt().coerceIn(30, maximum.coerceAtLeast(30))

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

    fun columns(width: Float, count: Int, mode: String, compact: Boolean, gap: Float, fontScale: Float, autoMaxColumns: Int = 3): Int {
        if (count < 1 || mode == "column") return 1
        val minimum = (if (compact && (mode != "auto" || autoMaxColumns <= 3)) 92f else 122f) * fontScale.coerceAtLeast(1f)
        val fitting = floor((width + gap) / (minimum + gap)).toInt().coerceAtLeast(1)
        val preferred = when {
            mode == "auto" -> minOf(autoMaxColumns.coerceAtLeast(1), count)
            compact || mode == "grid" -> minOf(3, count)
            else -> count
        }
        return minOf(preferred, fitting)
    }

    /** Balance automatic rows (e.g. five tiles in 3+2 instead of 4+1). */
    fun balancedRowSizes(count: Int, maxColumns: Int): List<Int> {
        if (count <= 0) return emptyList()
        val columns = maxColumns.coerceIn(1, count)
        val rows = (count + columns - 1) / columns
        return List(rows) { index -> count / rows + if (index < count % rows) 1 else 0 }
    }

    fun tileWidth(width: Float, columns: Int, gap: Float): Float =
        ((width - (columns.coerceAtLeast(1) - 1) * gap) / columns.coerceAtLeast(1)).coerceAtLeast(0f)

    /** Enlarge a single automatic tablet row without changing explicit card heights or phone rows. */
    fun automaticTileMinHeight(profile: BoardDisplayProfile, automatic: Boolean, rowCount: Int, tileWidth: Float): Float =
        if (automatic && rowCount == 1 && !profile.isLandscape && !profile.isTelevision && profile.widthClass != BoardWidthClass.COMPACT)
            (tileWidth * 1.25f).coerceIn(144f, 200f)
        else 0f

    fun tilePadding(width: Float, requested: Int): Float =
        requested.coerceIn(0, 80).toFloat().coerceAtMost(width * .12f)

    fun occasionsAtTop(position: String, compact: Boolean): Boolean =
        position == "header"

    // Side pills show today's sunrise. If tomorrow's rows are displayed, keep its sunrise tile.
    fun sunriseTileVisible(position: String, tomorrow: Boolean): Boolean = position == "cards" || tomorrow
}
