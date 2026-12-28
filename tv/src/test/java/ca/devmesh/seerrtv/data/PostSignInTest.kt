package ca.devmesh.seerrtv.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostSignInTest {

    private val apiUrl = "https://seerr.example.com/api/v1"

    /** Checks tokens the way Seerr does with CSRF protection on. */
    private fun csrfServer() = MockEngine { request ->
        val valid = request.headers["Cookie"] == "_csrf=secret" && request.headers["X-XSRF-TOKEN"] == "tok/en"
        when {
            request.method == HttpMethod.Get -> respond(
                "{}",
                headers = headersOf(
                    HttpHeaders.SetCookie,
                    listOf("_csrf=secret; Path=/; HttpOnly", "XSRF-TOKEN=tok%2Fen; Path=/")
                )
            )
            valid -> respond("signed in")
            else -> respond("""{"message":"invalid csrf token"}""", HttpStatusCode.Forbidden)
        }
    }

    @Test
    fun csrfProtectionOn_fetchesATokenAndSignsIn() = runBlocking {
        val engine = csrfServer()
        val response = HttpClient(engine).postSignIn(apiUrl, "auth/local", "{}")

        assertEquals("signed in", response.bodyAsText())
        assertEquals("secret", response.sentCsrfCookie())
        assertEquals(3, engine.requestHistory.size)
    }

    @Test
    fun csrfProtectionOff_sendsOnePlainPost() = runBlocking {
        val engine = MockEngine { respond("signed in") }
        val response = HttpClient(engine).postSignIn(apiUrl, "auth/local", "{}")

        assertNull(response.sentCsrfCookie())
        assertNull(engine.requestHistory.single().headers["X-XSRF-TOKEN"])
    }

    @Test
    fun wrongPassword_isNotRetried() = runBlocking {
        val engine = MockEngine { respond("""{"message":"Access denied."}""", HttpStatusCode.Forbidden) }
        val response = HttpClient(engine).postSignIn(apiUrl, "auth/local", "{}")

        assertEquals("""{"message":"Access denied."}""", response.bodyAsText())
        assertEquals(1, engine.requestHistory.size)
    }
}
