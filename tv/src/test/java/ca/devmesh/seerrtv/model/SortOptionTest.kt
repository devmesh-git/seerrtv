package ca.devmesh.seerrtv.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SortOptionTest {
    /** The values Seerr 3.5.2 accepts; it silently sorts by popularity for anything else. */
    private val movieSorts = setOf("popularity", "release_date", "vote_average", "original_title")
    private val seriesSorts = setOf("popularity", "first_air_date", "vote_average", "original_name")

    @Test
    fun `every sort offered is one Seerr knows for that media type`() {
        for ((type, known) in listOf(MediaType.MOVIE to movieSorts, MediaType.TV to seriesSorts)) {
            val sent = BrowseModels.SortOption.forMediaType(type).map { it.apiParameterFor(type) }
            assertEquals(known.flatMap { listOf("$it.asc", "$it.desc") }.toSet(), sent.toSet())
        }
    }
}
