package ca.devmesh.seerrtv.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Slider data `region,providerIds` must become separate watchRegion/watchProviders params (issue #24). */
class StreamingServicesEndpointTest {

    @Test
    fun `single provider is split from region`() {
        assertEquals(
            "discover/movies?watchRegion=ES&watchProviders=63",
            streamingServicesEndpoint("discover/movies", "ES,63")
        )
    }

    @Test
    fun `multiple providers keep their pipe, encoded`() {
        assertEquals(
            "discover/tv?watchRegion=US&watchProviders=8%7C9",
            streamingServicesEndpoint("discover/tv", "US,8|9")
        )
    }
}
