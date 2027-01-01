package ca.devmesh.seerrtv.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CreditsShownForTest {
    private fun credit(id: Int, type: String, votes: Int?, character: String? = null, job: String? = null) =
        CreditItem(id = id, mediaType = type, voteCount = votes, character = character, job = job)

    private val credits = CombinedCredits(
        id = 1,
        cast = listOf(
            credit(1, "movie", 10, character = "Guard"),
            credit(2, "tv", null),
            credit(3, "movie", 500),
            credit(1, "tv", 90), // same id as the first movie, but another title
            credit(1, "movie", 10, character = "King")
        ),
        crew = listOf(credit(4, "tv", 5, job = "Writer"), credit(4, "tv", 5, job = "Director"))
    )

    private fun List<CreditItem>.titles() = map { it.mediaType to it.id }

    @Test
    fun `all credits are listed once per title, most voted first`() {
        val shown = credits.shownFor(null)
        assertEquals(listOf("movie" to 3, "tv" to 1, "movie" to 1, "tv" to 2), shown.cast.titles())
        assertEquals("Guard, King", shown.cast[2].character)
        assertEquals("Writer, Director", shown.crew.single().job)
    }

    @Test
    fun `a type keeps only that type in both lists`() {
        assertEquals(listOf("movie" to 3, "movie" to 1), credits.shownFor(MediaType.MOVIE).cast.titles())
        assertEquals(emptyList<CreditItem>(), credits.shownFor(MediaType.MOVIE).crew)
        assertEquals(listOf("tv" to 1, "tv" to 2), credits.shownFor(MediaType.TV).cast.titles())
    }
}
