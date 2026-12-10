package ca.devmesh.seerrtv.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeerrHostCredentialsTest {

    @Test
    fun lookAlikeHosts_areNotTheSeerrHost() {
        assertFalse(isSeerrHost("http://10.0.0.12/a.png".toHttpUrl(), "http://10.0.0.1"))
        assertFalse(isSeerrHost("https://seerr.example.com.evil.net/a.png".toHttpUrl(), "https://seerr.example.com"))
        assertTrue(isSeerrHost("http://10.0.0.1:5055/avatarproxy/x".toHttpUrl(), "http://10.0.0.1:5055"))
        // http -> https redirect on the same host keeps credentials.
        assertTrue(isSeerrHost("https://seerr.example.com/api/v1/request".toHttpUrl(), "http://seerr.example.com"))
    }

    @Test
    fun redirectToAnotherHost_dropsEveryCredential() {
        val request = Request.Builder().url("https://auth.example.com/login")
            .header("X-Api-Key", "k").header("Cookie", "connect.sid=s")
            .header("X-XSRF-TOKEN", "x").header("CF-Access-Client-Id", "id")
            .header("CF-Access-Client-Secret", "secret").header("User-Agent", "SeerrTV")
            .build()

        val stripped = stripCredentialsOffSeerrHost(request, "https://seerr.example.com")

        SEERR_CREDENTIAL_HEADERS.forEach { assertNull(it, stripped.header(it)) }
        assertEquals("SeerrTV", stripped.header("User-Agent"))
    }

    @Test
    fun requestToTheSeerrHost_keepsCredentials() {
        val request = Request.Builder().url("https://seerr.example.com/api/v1/auth/me")
            .header("X-Api-Key", "k").build()
        assertEquals("k", stripCredentialsOffSeerrHost(request, "https://seerr.example.com").header("X-Api-Key"))
    }
}
