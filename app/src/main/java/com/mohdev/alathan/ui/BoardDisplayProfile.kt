// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

internal enum class BoardWidthClass { COMPACT, MEDIUM, EXPANDED, LARGE, EXTRA_LARGE }

/** The current app window, not device model or raw pixels, determines the layout. */
internal data class BoardDisplayProfile(
    val widthClass: BoardWidthClass,
    val isLandscape: Boolean,
    val isShort: Boolean,
    val isTelevision: Boolean,
) {
    // Tall/portrait windows and short handheld landscape use the scrollable board.
    // TV deliberately retains the bounded non-scrolling presentation.
    val useScrollableBoard: Boolean
        get() = !isTelevision && (!isLandscape || isShort)
    val autoMaxColumns: Int
        get() = if (widthClass == BoardWidthClass.COMPACT) 3 else 6

    companion object {
        fun classify(widthDp: Float, heightDp: Float, isTelevision: Boolean): BoardDisplayProfile {
            val widthClass = when {
                widthDp < 600f -> BoardWidthClass.COMPACT
                widthDp < 840f -> BoardWidthClass.MEDIUM
                widthDp < 1200f -> BoardWidthClass.EXPANDED
                widthDp < 1600f -> BoardWidthClass.LARGE
                else -> BoardWidthClass.EXTRA_LARGE
            }
            return BoardDisplayProfile(widthClass, widthDp > heightDp, heightDp < 480f, isTelevision)
        }
    }
}
