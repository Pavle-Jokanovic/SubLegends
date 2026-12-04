package com.example.sublegends.ui

import com.example.sublegends.game.Direction
import kotlin.test.Test
import kotlin.test.assertEquals

class HeadingWaterColorTest {

    @Test
    fun headingChangesTheWaterBackgroundColor() {
        val colors = Direction.entries.map(::headingWaterColor)

        assertEquals(Direction.entries.size, colors.distinct().size)
        assertEquals(SubPalette.NorthWater, headingWaterColor(Direction.NORTH))
        assertEquals(SubPalette.EastWater, headingWaterColor(Direction.EAST))
        assertEquals(SubPalette.SouthWater, headingWaterColor(Direction.SOUTH))
        assertEquals(SubPalette.WestWater, headingWaterColor(Direction.WEST))
    }
}
