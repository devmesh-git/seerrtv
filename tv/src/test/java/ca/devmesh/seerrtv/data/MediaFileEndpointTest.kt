package ca.devmesh.seerrtv.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** The server deletes the HD copy unless it is told the request is 4K. */
class MediaFileEndpointTest {

    @Test
    fun `a 4K request deletes the 4K copy`() {
        assertEquals("media/7/file?is4k=true", mediaFileEndpoint("7", is4k = true))
    }

    @Test
    fun `an HD request deletes the HD copy`() {
        assertEquals("media/7/file?is4k=false", mediaFileEndpoint("7", is4k = false))
    }
}
