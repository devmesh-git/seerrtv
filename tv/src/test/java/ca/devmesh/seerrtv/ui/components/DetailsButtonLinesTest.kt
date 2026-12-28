package ca.devmesh.seerrtv.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailsButtonLinesTest {

    // 1 2 3 on the first line, 4 5 on the second
    private val buttons = listOf(1, 2, 3, 4, 5)
    private val centers = mapOf(
        1 to Offset(100f, 40f),
        2 to Offset(400f, 40f),
        3 to Offset(700f, 40f),
        4 to Offset(80f, 136f),
        5 to Offset(300f, 136f)
    )

    @Test
    fun `down and up go to the closest button on the next line`() {
        assertEquals(4, buttonOnNextLine(1, buttons, centers, down = true))
        assertEquals(5, buttonOnNextLine(3, buttons, centers, down = true))
        assertEquals(2, buttonOnNextLine(5, buttons, centers, down = false))
    }

    @Test
    fun `there is nothing past the first and last line`() {
        assertNull(buttonOnNextLine(2, buttons, centers, down = false))
        assertNull(buttonOnNextLine(4, buttons, centers, down = true))
    }

    @Test
    fun `positions of buttons that are gone are ignored`() {
        assertNull(buttonOnNextLine(2, listOf(1, 2, 3), centers, down = true))
    }
}
