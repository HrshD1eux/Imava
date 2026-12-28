package com.hrshd1eux.imava.core.util

import android.content.Context
import android.net.Uri
import android.os.OperationCanceledException
import coil.request.Options
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreThumbnailFetcherTest {

    @Test
    fun testLoadThumbnailWithCancellation_nonCancelledExceptionReturnsNullForFallback(): Unit = runBlocking {
        val fetcher = MediaStoreThumbnailFetcher(
            context = mockk<Context>(relaxed = true),
            data = mockk<Uri>(relaxed = true),
            options = mockk<Options>(relaxed = true)
        )

        val result = fetcher.loadThumbnailWithCancellation<String> {
            throw RuntimeException("Thumbnail missing on disk")
        }
        assertNull(result)
    }

    @Test
    fun testLoadThumbnailWithCancellation_operationCanceledWhileActiveReturnsNull(): Unit = runBlocking {
        val fetcher = MediaStoreThumbnailFetcher(
            context = mockk<Context>(relaxed = true),
            data = mockk<Uri>(relaxed = true),
            options = mockk<Options>(relaxed = true)
        )

        val result = fetcher.loadThumbnailWithCancellation<String> {
            throw OperationCanceledException()
        }
        assertNull(result)
    }

    @Test
    fun testLoadThumbnailWithCancellation_coroutineCancelRethrowsCancellationException(): Unit = runBlocking {
        val fetcher = MediaStoreThumbnailFetcher(
            context = mockk<Context>(relaxed = true),
            data = mockk<Uri>(relaxed = true),
            options = mockk<Options>(relaxed = true)
        )

        var rethrewCancellation = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                fetcher.loadThumbnailWithCancellation<String> {
                    cancel("User scrolled away")
                    throw OperationCanceledException()
                }
            } catch (_: CancellationException) {
                rethrewCancellation = true
            }
        }
        job.join()

        assertTrue("Cancelled thumbnail load must rethrow CancellationException instead of falling back", rethrewCancellation)
        assertTrue(job.isCancelled)
    }
}
