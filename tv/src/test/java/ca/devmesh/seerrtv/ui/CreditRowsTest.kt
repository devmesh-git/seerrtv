package ca.devmesh.seerrtv.ui

import ca.devmesh.seerrtv.model.CombinedCredits
import ca.devmesh.seerrtv.model.CreditItem
import ca.devmesh.seerrtv.model.PersonDetails
import ca.devmesh.seerrtv.viewmodel.PersonScreenState
import org.junit.Assert.assertEquals
import org.junit.Test

class CreditRowsTest {
    private val title = listOf(CreditItem(id = 1, mediaType = "movie"))

    private fun rows(department: String, cast: List<CreditItem> = title, crew: List<CreditItem> = title) =
        PersonScreenState(
            personDetails = PersonDetails(
                id = 1, name = "", birthday = null, deathday = null, knownForDepartment = department,
                alsoKnownAs = emptyList(), gender = 0, biography = "", popularity = 0.0, placeOfBirth = null,
                profilePath = null, adult = false, imdbId = null, homepage = null
            ),
            combinedCredits = CombinedCredits(cast = cast, crew = crew, id = 1)
        ).creditRows()

    @Test
    fun `appearances come first only for people known for acting`() {
        assertEquals(listOf(PersonScreenFocus.KnownFor, PersonScreenFocus.Crew), rows("Acting"))
        assertEquals(listOf(PersonScreenFocus.Crew, PersonScreenFocus.KnownFor), rows("Directing"))
    }

    @Test
    fun `a row without titles is left out`() {
        assertEquals(listOf(PersonScreenFocus.KnownFor), rows("Directing", crew = emptyList()))
        assertEquals(emptyList<PersonScreenFocus>(), rows("Acting", cast = emptyList(), crew = emptyList()))
    }
}
