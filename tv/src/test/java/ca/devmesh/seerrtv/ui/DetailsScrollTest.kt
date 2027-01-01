package ca.devmesh.seerrtv.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DetailsScrollTest {
    private fun reveal(current: Int, top: Int, bottom: Int) =
        revealScroll(current, viewport = 400, top = top, bottom = bottom, margin = 20, max = 1000)

    @Test
    fun `stays put when the target is already in view`() = assertEquals(100, reveal(100, 200, 300))

    @Test
    fun `scrolls down only until the bottom shows`() = assertEquals(320, reveal(100, 600, 700))

    @Test
    fun `scrolls up only until the top shows`() = assertEquals(180, reveal(500, 200, 300))

    @Test
    fun `shows the top of a target taller than the screen`() = assertEquals(280, reveal(0, 300, 900))

    @Test
    fun `stays within the page`() {
        assertEquals(0, reveal(100, 5, 50))
        assertEquals(1000, reveal(900, 1350, 1500))
    }
}
