package ca.devmesh.seerrtv.util

import ca.devmesh.seerrtv.data.SeerrApiService.SeerrConfig
import ca.devmesh.seerrtv.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Guards which saved profile "Add profile" updates; a wrong match overwrites someone's sign-in. */
class FindProfileForServerUserTest {

    private fun profile(id: String, userId: Int?, hostname: String = "seerr.example.com") = UserProfile(
        id = id,
        name = "same name",
        avatarInitials = "SN",
        avatarColor = "PURPLE",
        serverUserId = userId,
        config = SeerrConfig(
            protocol = "http",
            hostname = hostname,
            authType = "plex",
            isSubmitted = true,
            createdAt = "0"
        )
    )

    private val profiles = listOf(
        profile("not-recorded", null),
        profile("other-server", 1, "other.example.com"),
        profile("first", 1),
        profile("second", 2)
    )

    private fun find(hostname: String, userId: Int?) =
        SharedPreferencesUtil.findProfileForServerUser(profiles, hostname, userId)?.id

    @Test
    fun `the same user on the same server is found`() {
        assertEquals("first", find("seerr.example.com", 1))
        assertEquals("second", find("Seerr.Example.com", 2))
    }

    @Test
    fun `the same id on another server is a different person`() {
        assertEquals("other-server", find("other.example.com", 1))
        assertNull(find("third.example.com", 1))
        assertNull(find("seerr.example.com:5055", 1))
    }

    @Test
    fun `a different user with the same name is not matched`() {
        assertNull(find("seerr.example.com", 3))
    }

    @Test
    fun `an unknown user id matches nothing, not even a profile without one`() {
        assertNull(find("seerr.example.com", null))
    }
}
