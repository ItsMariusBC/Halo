/*
 * Copyright (C) 2026 Halo contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.clyse.halo.ui.common.grid

import org.junit.Assert.assertEquals
import org.junit.Test

class GridTemplateManagerTest {
    private fun item(id: String, col: Int, row: Int, colSpan: Int, rowSpan: Int) =
        DynamicGridLayout.ItemLayoutData(id, col, row, colSpan, rowSpan)

    @Test
    fun rowsAreStretchedAndColumnsKept() {
        val clock = item("clock", 0, 1, 3, 2).apply {
            minRowSpan = 1
            maxRowSpan = 3
            minColSpan = 2
        }

        val scaled = GridTemplateManager.scaleRows(mapOf("clock" to clock), 4).getValue("clock")

        assertEquals(listOf(0, 4, 3, 8), listOf(scaled.col, scaled.row, scaled.colSpan, scaled.rowSpan))
        assertEquals(4, scaled.minRowSpan)
        assertEquals(12, scaled.maxRowSpan)
        assertEquals(2, scaled.minColSpan)
    }

    @Test
    fun noLimitStaysNoLimit() {
        val glance = item("glance", 0, 5, 4, 1)

        val scaled = GridTemplateManager.scaleRows(mapOf("glance" to glance), 4).getValue("glance")

        assertEquals(-1, scaled.maxRowSpan)
        assertEquals(-1, scaled.minHeight)
    }

    @Test
    fun theWholeLayoutComesAcross() {
        val layout = mapOf(
            "a" to item("a", 0, 0, 1, 1),
            "b" to item("b", 2, 3, 2, 1)
        )

        val scaled = GridTemplateManager.scaleRows(layout, 4)

        assertEquals(setOf("a", "b"), scaled.keys)
        assertEquals(12, scaled.getValue("b").row)
    }
}
