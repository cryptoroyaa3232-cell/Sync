package com.example

import com.example.ui.components.NavCapsuleMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavCapsuleMathTest {

    @Test
    fun dragFractionFromPointer_ltrCentersAndClamps() {
        val width = 400f
        // Center of each of the 4 slots (width 100 each): 50, 150, 250, 350
        assertEquals(0f, NavCapsuleMath.dragFractionFromPointer(50f, width, 4, isRtl = false), 0.001f)
        assertEquals(1f, NavCapsuleMath.dragFractionFromPointer(150f, width, 4, isRtl = false), 0.001f)
        assertEquals(2f, NavCapsuleMath.dragFractionFromPointer(250f, width, 4, isRtl = false), 0.001f)
        assertEquals(3f, NavCapsuleMath.dragFractionFromPointer(350f, width, 4, isRtl = false), 0.001f)

        // Halfway between tab 1 and tab 2
        assertEquals(1.5f, NavCapsuleMath.dragFractionFromPointer(200f, width, 4, isRtl = false), 0.001f)

        // Out-of-bounds edges clamp safely to [0, count - 1]
        assertEquals(0f, NavCapsuleMath.dragFractionFromPointer(-120f, width, 4, isRtl = false), 0.001f)
        assertEquals(3f, NavCapsuleMath.dragFractionFromPointer(999f, width, 4, isRtl = false), 0.001f)
    }

    @Test
    fun dragFractionFromPointer_rtlMirrorsCoordinates() {
        val width = 400f
        // In RTL, visual right side (pointerX = 350) corresponds to tab 0
        assertEquals(0f, NavCapsuleMath.dragFractionFromPointer(350f, width, 4, isRtl = true), 0.001f)
        assertEquals(1f, NavCapsuleMath.dragFractionFromPointer(250f, width, 4, isRtl = true), 0.001f)
        assertEquals(2f, NavCapsuleMath.dragFractionFromPointer(150f, width, 4, isRtl = true), 0.001f)
        assertEquals(3f, NavCapsuleMath.dragFractionFromPointer(50f, width, 4, isRtl = true), 0.001f)

        // Clamping holds in RTL too
        assertEquals(0f, NavCapsuleMath.dragFractionFromPointer(520f, width, 4, isRtl = true), 0.001f)
        assertEquals(3f, NavCapsuleMath.dragFractionFromPointer(-50f, width, 4, isRtl = true), 0.001f)
    }

    @Test
    fun dragFractionFromPointer_guardsInvalidInputs() {
        assertEquals(0f, NavCapsuleMath.dragFractionFromPointer(100f, 0f, 4, isRtl = false), 0.001f)
        assertEquals(0f, NavCapsuleMath.dragFractionFromPointer(100f, -20f, 4, isRtl = true), 0.001f)
        assertEquals(0f, NavCapsuleMath.dragFractionFromPointer(100f, 400f, 1, isRtl = false), 0.001f)
        assertEquals(0f, NavCapsuleMath.dragFractionFromPointer(100f, 400f, 0, isRtl = true), 0.001f)
    }

    @Test
    fun nearestTab_roundsAndClamps() {
        assertEquals(0, NavCapsuleMath.nearestTab(-0.8f, 4))
        assertEquals(0, NavCapsuleMath.nearestTab(0.49f, 4))
        assertEquals(1, NavCapsuleMath.nearestTab(0.5f, 4))
        assertEquals(2, NavCapsuleMath.nearestTab(1.7f, 4))
        assertEquals(3, NavCapsuleMath.nearestTab(3.9f, 4))
        assertEquals(0, NavCapsuleMath.nearestTab(2.0f, 1))
    }

    @Test
    fun indicatorTranslationPx_respectsDirectionAndBounds() {
        val slot = 70f
        assertEquals(0f, NavCapsuleMath.indicatorTranslationPx(0f, slot, 4, isRtl = false), 0.001f)
        assertEquals(105f, NavCapsuleMath.indicatorTranslationPx(1.5f, slot, 4, isRtl = false), 0.001f)
        assertEquals(210f, NavCapsuleMath.indicatorTranslationPx(5f, slot, 4, isRtl = false), 0.001f)

        // RTL translates leftward (negative X)
        assertEquals(-105f, NavCapsuleMath.indicatorTranslationPx(1.5f, slot, 4, isRtl = true), 0.001f)
        assertEquals(-210f, NavCapsuleMath.indicatorTranslationPx(3.5f, slot, 4, isRtl = true), 0.001f)
        assertEquals(0f, NavCapsuleMath.indicatorTranslationPx(-2f, slot, 4, isRtl = true), 0.001f)
        assertEquals(0f, NavCapsuleMath.indicatorTranslationPx(2f, slot, 1, isRtl = true), 0.001f)
    }

    @Test
    fun liquidStretchScaleX_staysWithinIdleAndDragBounds() {
        assertEquals(1.0f, NavCapsuleMath.liquidStretchScaleX(0f, isDragging = false), 0.001f)
        val idleMoving = NavCapsuleMath.liquidStretchScaleX(1.0f, isDragging = false)
        assertTrue(idleMoving in 1.0f..1.08f)

        val dragSlow = NavCapsuleMath.liquidStretchScaleX(0f, isDragging = true)
        assertEquals(1.045f, dragSlow, 0.001f)

        val dragFast = NavCapsuleMath.liquidStretchScaleX(10f, isDragging = true)
        assertEquals(1.08f, dragFast, 0.001f)

        // Negative velocity behaves symmetrically
        assertEquals(
            NavCapsuleMath.liquidStretchScaleX(0.25f, isDragging = true),
            NavCapsuleMath.liquidStretchScaleX(-0.25f, isDragging = true),
            0.001f
        )
    }
}
