package ca.devmesh.seerrtv.data

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRefresherTest {

    private class FakeServer(var signInSucceeds: Boolean = true) {
        val signIns = AtomicInteger()
        @Volatile var hasSession = true

        val refresher = SessionRefresher(
            hasSession = { hasSession },
            signIn = {
                hasSession = false
                signIns.incrementAndGet()
                delay(50) // long enough for every parallel caller to queue up behind the lock
                if (signInSucceeds) {
                    hasSession = true
                    ApiResult.Success(Unit)
                } else {
                    ApiResult.Error(Exception("rejected"), 401)
                }
            }
        )
    }

    @Test
    fun parallelRequestsMeetingOneExpiredSession_signInOnce() = runBlocking {
        val server = FakeServer()
        val seen = server.refresher.generation

        val results = (1..10).map {
            async(Dispatchers.Default) { server.refresher.refresh(generationSeen = seen) }
        }.awaitAll()

        assertEquals(1, server.signIns.get())
        assertTrue(results.all { it is ApiResult.Success })
    }

    @Test
    fun requestRejectedWithTheNewSession_signsInAgain() = runBlocking {
        val server = FakeServer()
        server.refresher.refresh(generationSeen = server.refresher.generation)
        // This request was sent with the session from that sign-in, and was rejected too.
        server.refresher.refresh(generationSeen = server.refresher.generation)

        assertEquals(2, server.signIns.get())
    }

    @Test
    fun failedSignIn_isRetriedByTheNextRequest() = runBlocking {
        val server = FakeServer(signInSucceeds = false)
        val seen = server.refresher.generation

        assertTrue(server.refresher.refresh(seen) is ApiResult.Error)
        server.signInSucceeds = true
        assertTrue(server.refresher.refresh(seen) is ApiResult.Success)

        assertEquals(2, server.signIns.get())
        assertEquals(seen + 1, server.refresher.generation)
    }
}
