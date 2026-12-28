package ca.devmesh.seerrtv.ui

import ca.devmesh.seerrtv.model.Media
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeaderFactsTest {

    private val genres = mapOf(18 to "Drama", 9648 to "Mystery")

    private fun media(genreIds: List<Int>? = null, vote: Double? = null) = Media(
        id = 1,
        mediaType = "tv",
        name = "Show",
        firstAirDate = "2031-03-04",
        genreIds = genreIds,
        voteAverage = vote
    )

    @Test
    fun `lists known genres and the rating`() {
        assertEquals("Drama, Mystery  |  TMDB 78%", headerFacts(media(listOf(18, 9648, 5), 7.84), genres))
    }

    @Test
    fun `leaves out what is unknown`() {
        assertEquals("TMDB 78%", headerFacts(media(vote = 7.84), genres))
        assertEquals("Drama", headerFacts(media(listOf(18), 0.0), genres))
        assertEquals("", headerFacts(media(), genres))
    }

    @Test
    fun `year comes from the date that fits the type`() {
        assertEquals("2031", headerYear(media()))
        assertNull(headerYear(media().copy(mediaType = "movie")))
        assertNull(headerYear(media().copy(firstAirDate = "")))
    }
}
