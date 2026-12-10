package ca.devmesh.seerrtv.model

import ca.devmesh.seerrtv.data.seerrApiJson
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class IssueSerializationTest {

    /** The shape Seerr sends in a title's `mediaInfo.issues`: no problemSeason, problemEpisode or message. */
    @Test
    fun issueWithoutProblemSeasonAndEpisode_decodesAsAMovieIssue() {
        val json = """{"id":1,"issueType":1,"status":1,
            "createdAt":"2026-12-10T15:29:50.000Z","updatedAt":"2026-12-10T15:29:50.000Z"}"""

        val issue = seerrApiJson.decodeFromString<Issue>(json)

        assertEquals(0, issue.problemSeason)
        assertEquals(JsonPrimitive(0), issue.problemEpisode)
    }
}
