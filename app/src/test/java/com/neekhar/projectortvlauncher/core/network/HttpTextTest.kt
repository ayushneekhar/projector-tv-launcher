package com.neekhar.projectortvlauncher.core.network

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpTextTest {
    @Test
    fun cancellingPendingRequestCancelsOkHttpCall() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor {
            started.complete(Unit)
            release.await(5, TimeUnit.SECONDS)
            throw IOException("Request stopped")
        }.build()
        val call = client.newCall(Request.Builder().url("https://example.invalid/").build())
        try {
            val job = launch { call.awaitText() }
            withTimeout(3_000L) { started.await() }
            job.cancelAndJoin()
            assertTrue(call.isCanceled())
        } finally {
            release.countDown()
            client.dispatcher.executorService.shutdown()
        }
    }
}
