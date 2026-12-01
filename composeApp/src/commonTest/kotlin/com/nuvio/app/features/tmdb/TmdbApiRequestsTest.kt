package com.nuvio.app.features.tmdb

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals

class TmdbApiRequestsTest {
    private val url = buildTmdbUrl("tv/138501", "fixture-key", mapOf("language" to "en"))

    @Test
    fun identicalOverlappingGetsShareOneResponseAndLaterGetsFetchAgain() = runTest {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var calls = 0
        val requests = TmdbApiRequests {
            calls++
            started.complete(Unit)
            finish.await()
            "response $calls"
        }
        val first = async { requests.get(url) }
        started.await()
        val second = async { requests.get(url) }
        yield()

        assertEquals(1, calls)
        finish.complete(Unit)
        assertEquals("response 1", first.await())
        assertEquals("response 1", second.await())
        assertEquals("response 2", requests.get(url))
    }

    @Test
    fun differentLanguagesAndCredentialsStaySeparate() = runTest {
        val french = buildTmdbUrl("tv/138501", "fixture-key", mapOf("language" to "fr"))
        val otherKey = buildTmdbUrl("tv/138501", "other-fixture-key", mapOf("language" to "en"))
        val finish = CompletableDeferred<Unit>()
        val received = mutableListOf<String>()
        val requests = TmdbApiRequests { requestUrl ->
            received += requestUrl
            finish.await()
            requestUrl
        }
        val responses = listOf(url, french, otherKey).map { requestUrl -> async { requests.get(requestUrl) } }
        yield()
        assertEquals(setOf(url, french, otherKey), received.toSet())
        finish.complete(Unit)
        assertEquals(listOf(url, french, otherKey), responses.map { it.await() })
    }

    @Test
    fun overlappingFailuresAreSharedAndCanBeRetried() = runTest {
        val failure = IllegalStateException("fixture error")
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var calls = 0
        val requests = TmdbApiRequests {
            if (++calls == 1) {
                started.complete(Unit)
                finish.await()
                throw failure
            }
            "recovered"
        }
        val first = async { runCatching { requests.get(url) }.exceptionOrNull() }
        started.await()
        val second = async { runCatching { requests.get(url) }.exceptionOrNull() }
        yield()
        finish.complete(Unit)
        assertEquals(failure.message, first.await()?.message)
        assertEquals(failure.message, second.await()?.message)
        assertEquals("recovered", requests.get(url))
        assertEquals(2, calls)
    }

    @Test
    fun cancellingOwnerLetsAnActiveWaiterRetry() = runTest {
        val started = CompletableDeferred<Unit>()
        var calls = 0
        val requests = TmdbApiRequests {
            if (++calls == 1) {
                started.complete(Unit)
                awaitCancellation()
            }
            "replacement"
        }
        val owner = async { requests.get(url) }
        started.await()
        val waiter = async { requests.get(url) }
        yield()
        owner.cancelAndJoin()

        assertEquals("replacement", waiter.await())
        assertEquals(2, calls)
    }
}
