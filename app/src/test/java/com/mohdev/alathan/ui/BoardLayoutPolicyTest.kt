// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import org.junit.Assert.*
import org.junit.Test

class BoardLayoutPolicyTest {
    @Test fun eventGridRespectsAvailableWidthAndAccessibility() {
        assertEquals(3, BoardLayoutPolicy.eventColumns(560f, 1f))
        assertEquals(3, BoardLayoutPolicy.eventColumns(832f, 1f))
        assertEquals(2, BoardLayoutPolicy.eventColumns(560f, 1.4f))
        assertEquals(1, BoardLayoutPolicy.eventColumns(320f, 1f))
    }

    @Test fun inlineFactsRequireEnoughSpaceForBothValues() {
        assertTrue(BoardLayoutPolicy.compactFacts(288f, "auto", 1f, true))
        assertFalse(BoardLayoutPolicy.compactFacts(260f, "auto", 1f, true))
        assertFalse(BoardLayoutPolicy.compactFacts(328f, "auto", 1f, true))
        assertFalse(BoardLayoutPolicy.compactFacts(288f, "auto", 1.3f, true))
        assertFalse(BoardLayoutPolicy.compactFacts(288f, "grid", 1f, true))
        assertFalse(BoardLayoutPolicy.compactFacts(288f, "auto", 1f, false))
    }

    @Test fun headerClockOnlyOnAutomaticPortraitHandhelds() {
        for ((w, h) in listOf(320f to 640f, 360f to 800f, 412f to 892f, 600f to 960f, 800f to 1280f)) {
            val portrait = BoardDisplayProfile.classify(w, h, false)
            assertTrue(BoardLayoutPolicy.headerClock(portrait, "auto"))
            assertFalse(BoardLayoutPolicy.headerClock(portrait.copy(isTelevision = true), "auto"))
            assertFalse(BoardLayoutPolicy.headerClock(BoardDisplayProfile.classify(h, w, false), "auto"))
            for (mode in listOf("column", "grid", "row")) assertFalse(BoardLayoutPolicy.headerClock(portrait, mode))
        }
    }

    @Test fun splitOnlyWhenBothHandheldPanelsFit() {
        val wide = BoardDisplayProfile.classify(960f, 450f, false)
        assertTrue(BoardLayoutPolicy.splitBoard(wide, 928f, "auto", 1f))
        assertFalse(BoardLayoutPolicy.splitBoard(wide, 759f, "auto", 1f))
        assertFalse(BoardLayoutPolicy.splitBoard(wide, 928f, "grid", 1f))
        assertFalse(BoardLayoutPolicy.splitBoard(wide, 928f, "auto", 1.4f))
        assertFalse(BoardLayoutPolicy.splitBoard(wide.copy(isTelevision = true), 928f, "auto", 1f))
        val tablet = BoardDisplayProfile.classify(800f, 1280f, false)
        assertTrue(BoardLayoutPolicy.prayersFirst(tablet, 1120f, "auto"))
        assertFalse(BoardLayoutPolicy.splitBoard(tablet, 768f, "auto", 1f))
    }

    @Test fun smallTilesUseAvailableWidthAndRespectManualLayout() {
        assertTrue(BoardLayoutPolicy.tightTiles(288f, true))
        assertFalse(BoardLayoutPolicy.tightTiles(320f, true))
        assertFalse(BoardLayoutPolicy.tightTiles(288f, false))
    }

    @Test fun prayerPriorityIsLimitedToAutomaticScrollingBoards() {
        for ((w, h) in listOf(320f to 640f, 360f to 800f, 412f to 892f, 600f to 960f, 960f to 420f)) {
            val window = BoardDisplayProfile.classify(w, h, false)
            assertTrue(BoardLayoutPolicy.prayersFirst(window, h - 96f, "auto"))
            for (mode in listOf("grid", "row", "column"))
                assertFalse(BoardLayoutPolicy.prayersFirst(window, h - 96f, mode))
            assertFalse(BoardLayoutPolicy.prayersFirst(window.copy(isTelevision = true), h, "auto"))
        }
        assertFalse(BoardLayoutPolicy.prayersFirst(BoardDisplayProfile.classify(900f, 1200f, false), 1080f, "auto"))
    }

    @Test fun boundedTvColumnsNeverLoseRows() {
        for (n in 0..6) {
            assertEquals(n.coerceAtLeast(1), BoardLayoutPolicy.tvColumns(n, "row"))
            assertEquals(n.coerceIn(1, 3), BoardLayoutPolicy.tvColumns(n, "grid"))
            assertEquals(1, BoardLayoutPolicy.tvColumns(n, "column"))
        }
    }

    @Test fun typicalTvSizesFitAllSixTiles() {
        for ((w, h) in listOf(960f to 540f, 1280f to 720f, 1920f to 1080f)) {
            val margin = BoardLayoutPolicy.margin(w, h, 48, false)
            val actualWidth = w - 2 * margin
            val zoom = BoardLayoutPolicy.zoom(actualWidth, h - 2 * margin, false, 100)
            val logicalWidth = actualWidth / zoom
            val gap = BoardLayoutPolicy.gap(16, logicalWidth)
            val columns = BoardLayoutPolicy.columns(logicalWidth, 6, "row", false, gap, 1f)
            assertEquals(6, columns)
            val tile = BoardLayoutPolicy.tileWidth(logicalWidth, columns, gap)
            assertTrue(tile >= 122f)
            assertEquals(logicalWidth, tile * columns + gap * (columns - 1), .01f)
        }
    }

    @Test fun narrowAndZoomedLayoutsWrapRatherThanOverflow() {
        assertEquals(3, BoardLayoutPolicy.columns(328f, 6, "row", true, 16f, 1f))
        assertEquals(2, BoardLayoutPolicy.columns(240f, 6, "grid", true, 16f, 1f))
        assertEquals(1, BoardLayoutPolicy.columns(80f, 6, "row", true, 8f, 2f))
        assertEquals(1, BoardLayoutPolicy.columns(1200f, 6, "column", false, 16f, 1f))
        assertEquals(3, BoardLayoutPolicy.columns(1280f, 5, "grid", false, 16f, 1f))
        assertTrue(BoardLayoutPolicy.columns(700f, 6, "row", false, 16f, 1.5f) < 6)
    }

    @Test fun boundedControlsPreserveUsableSpace() {
        val margin = BoardLayoutPolicy.margin(700f, 400f, 200, false)
        assertEquals(56f, margin, .001f)
        assertEquals(.6f, BoardLayoutPolicy.zoom(360f, 640f, true, 0), .001f)
        assertEquals(1.6f, BoardLayoutPolicy.zoom(360f, 640f, true, 999), .001f)
        val width = 300f
        val gap = BoardLayoutPolicy.gap(80, width)
        val columns = BoardLayoutPolicy.columns(width, 6, "row", true, gap, 1f)
        val tile = BoardLayoutPolicy.tileWidth(width, columns, gap)
        assertTrue(tile > 0f)
        assertTrue(BoardLayoutPolicy.tilePadding(tile, 80) <= tile * .12f)
        assertEquals(width, tile * columns + gap * (columns - 1), .01f)
    }

    @Test fun windowClassificationUsesDpAndTvFeatures() {
        assertEquals(BoardWidthClass.COMPACT, BoardDisplayProfile.classify(599f, 900f, false).widthClass)
        assertEquals(BoardWidthClass.MEDIUM, BoardDisplayProfile.classify(600f, 960f, false).widthClass)
        assertEquals(BoardWidthClass.EXPANDED, BoardDisplayProfile.classify(840f, 1280f, false).widthClass)
        assertEquals(BoardWidthClass.LARGE, BoardDisplayProfile.classify(1200f, 800f, false).widthClass)
        assertEquals(BoardWidthClass.EXTRA_LARGE, BoardDisplayProfile.classify(1600f, 900f, false).widthClass)
        assertTrue(BoardDisplayProfile.classify(915f, 412f, false).useScrollableBoard)
        assertFalse(BoardDisplayProfile.classify(1280f, 800f, false).useScrollableBoard)
        assertFalse(BoardDisplayProfile.classify(960f, 540f, true).useScrollableBoard)
        assertFalse(BoardDisplayProfile.classify(540f, 960f, true).useScrollableBoard)
    }

    @Test fun automaticLayoutFitsMeasuredSpaceAndAccessibility() {
        assertEquals(2, BoardLayoutPolicy.columns(288f, 5, "auto", true, 16f, 1f, 3))
        assertEquals(3, BoardLayoutPolicy.columns(328f, 5, "auto", true, 16f, 1f, 3))
        assertEquals(4, BoardLayoutPolicy.columns(568f, 5, "auto", true, 16f, 1f, 6))
        assertEquals(5, BoardLayoutPolicy.columns(768f, 5, "auto", true, 16f, 1f, 6))
        assertTrue(BoardLayoutPolicy.columns(768f, 5, "auto", true, 16f, 2f, 6) < 5)
        assertEquals(5, BoardLayoutPolicy.tvColumns(5, "auto"))
        assertEquals(3, BoardLayoutPolicy.columns(768f, 5, "grid", true, 16f, 1f, 6))
        assertEquals(1, BoardLayoutPolicy.columns(768f, 5, "column", true, 16f, 1f, 6))
    }

    @Test fun automaticRowsBalanceAndNeverLoseTiles() {
        assertEquals(listOf(3, 2), BoardLayoutPolicy.balancedRowSizes(5, 3))
        assertEquals(listOf(3, 2), BoardLayoutPolicy.balancedRowSizes(5, 4))
        assertEquals(listOf(5), BoardLayoutPolicy.balancedRowSizes(5, 5))
        assertEquals(listOf(2, 2, 1), BoardLayoutPolicy.balancedRowSizes(5, 2))
        for (n in 0..6) for (max in 1..6) {
            val rows = BoardLayoutPolicy.balancedRowSizes(n, max)
            assertEquals(n, rows.sum())
            assertTrue(rows.all { it in 1..max })
        }
    }

    @Test fun automaticTabletTileHeightIsBoundedAndOptIn() {
        val tablet = BoardDisplayProfile.classify(800f, 1280f, false)
        val phone = BoardDisplayProfile.classify(411f, 914f, false)
        assertEquals(175f, BoardLayoutPolicy.automaticTileMinHeight(tablet, true, 1, 140f), .001f)
        assertEquals(200f, BoardLayoutPolicy.automaticTileMinHeight(tablet, true, 1, 500f), .001f)
        assertEquals(0f, BoardLayoutPolicy.automaticTileMinHeight(tablet, false, 1, 140f), .001f)
        assertEquals(0f, BoardLayoutPolicy.automaticTileMinHeight(tablet, true, 2, 140f), .001f)
        assertEquals(0f, BoardLayoutPolicy.automaticTileMinHeight(phone, true, 1, 140f), .001f)
    }

    @Test fun denseDefaultsRespectManualLayoutZoomAndAccessibility() {
        val small = BoardDisplayProfile.classify(320f, 640f, false)
        val large = BoardDisplayProfile.classify(800f, 1280f, false)
        assertTrue(BoardLayoutPolicy.useDenseDefaults(small, 520f, "auto", 100, 1f))
        assertFalse(BoardLayoutPolicy.useDenseDefaults(small, 520f, "grid", 100, 1f))
        assertFalse(BoardLayoutPolicy.useDenseDefaults(small, 520f, "auto", 120, 1f))
        assertFalse(BoardLayoutPolicy.useDenseDefaults(small, 520f, "auto", 100, 1.5f))
        assertFalse(BoardLayoutPolicy.useDenseDefaults(large, 1100f, "auto", 100, 1f))
        assertEquals(10, BoardLayoutPolicy.adaptiveDefault(16, 16, 10, true))
        assertEquals(22, BoardLayoutPolicy.adaptiveDefault(22, 16, 10, true))
        assertEquals(16, BoardLayoutPolicy.adaptiveDefault(16, 16, 10, false))
        assertEquals(57, BoardLayoutPolicy.automaticClockSize(288f, 150))
        assertEquals(150, BoardLayoutPolicy.automaticClockSize(900f, 150))
    }

    @Test fun placementChangesPresentationOnly() {
        assertFalse(BoardLayoutPolicy.occasionsAtTop("auto", false))
        assertFalse(BoardLayoutPolicy.occasionsAtTop("auto", true))
        assertTrue(BoardLayoutPolicy.occasionsAtTop("header", true))
        assertTrue(BoardLayoutPolicy.occasionsAtTop("header", false))
        assertFalse(BoardLayoutPolicy.occasionsAtTop("bottom", false))
        assertFalse(BoardLayoutPolicy.sunriseTileVisible("clock", false))
        assertFalse(BoardLayoutPolicy.sunriseTileVisible("header", false))
        assertTrue(BoardLayoutPolicy.sunriseTileVisible("cards", false))
        assertTrue(BoardLayoutPolicy.sunriseTileVisible("clock", true))
    }
}
