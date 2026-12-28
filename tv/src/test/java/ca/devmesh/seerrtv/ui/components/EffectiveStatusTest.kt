package ca.devmesh.seerrtv.ui.components

import ca.devmesh.seerrtv.model.MediaInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class EffectiveStatusTest {

    private fun status(regular: Int, fourK: Int) = MediaInfo(
        id = 1, mediaType = "movie", tmdbId = 1, status = regular, status4k = fourK,
        createdAt = "", updatedAt = "", lastSeasonChange = ""
    ).effectiveStatus()

    @Test
    fun `the higher priority of the two versions wins`() {
        assertEquals(5, status(3, 5))
        assertEquals(4, status(4, 2))
        assertEquals(2, status(3, 2))
        assertEquals(3, status(3, 1))
        assertEquals(6, status(6, 5))
        assertEquals(7, status(5, 7))
    }

    @Test
    fun `a title nobody requested has no status`() {
        assertEquals(0, status(1, 1))
        assertEquals(0, status(0, 1))
    }
}
