package ca.devmesh.seerrtv.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Signs in again for requests whose session expired or was rejected. Home rows load in
 * parallel, so a dozen requests can meet the same expired session at once; only the first
 * signs in, and the rest reuse that session.
 *
 * [generation] goes up after every successful sign-in. A caller passes the generation it saw
 * when its request was sent: if a sign-in has completed since, and a session exists, it is
 * reused instead of signing in again. The session object itself can't tell callers apart, as
 * any response (even the 401) may replace its cookies.
 */
internal class SessionRefresher(
    private val hasSession: () -> Boolean,
    private val signIn: suspend () -> ApiResult<Unit>
) {
    private val lock = Mutex()

    @Volatile
    var generation = 0
        private set

    suspend fun refresh(generationSeen: Int): ApiResult<Unit> = lock.withLock {
        if (hasSession() && generation != generationSeen) return@withLock ApiResult.Success(Unit)
        signIn().also { if (it is ApiResult.Success) generation++ }
    }
}
