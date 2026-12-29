package com.hrshd1eux.imava.core.ocr

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OcrModelManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        OcrModelManager.getTessDataDir(context).deleteRecursively()
    }

    @After
    fun tearDown() {
        OcrModelManager.getTessDataDir(context).deleteRecursively()
    }

    @Test
    fun modelLifecycle_rejectsTruncatedFile_acceptsFullSize_andDeletesCleanly() {
        assertFalse(OcrModelManager.isModelReady(context))
        assertEquals(0L, OcrModelManager.getModelSizeBytes(context))

        val modelFile = OcrModelManager.getModelFile(context)
        assertTrue(modelFile.parentFile!!.exists())

        // Truncated corrupt download (< 3MB threshold) MUST NOT be reported ready
        modelFile.writeBytes(ByteArray(1024))
        assertFalse(OcrModelManager.isModelReady(context))
        assertEquals(1024L, OcrModelManager.getModelSizeBytes(context))

        // Full-sized model passes readiness check
        modelFile.writeBytes(ByteArray(3_100_000))
        assertTrue(OcrModelManager.isModelReady(context))
        assertEquals(3_100_000L, OcrModelManager.getModelSizeBytes(context))

        // Delete removes file and second delete is idempotent
        assertTrue(OcrModelManager.deleteModel(context))
        assertFalse(modelFile.exists())
        assertTrue(OcrModelManager.deleteModel(context))
        assertFalse(OcrModelManager.isModelReady(context))
    }
}
