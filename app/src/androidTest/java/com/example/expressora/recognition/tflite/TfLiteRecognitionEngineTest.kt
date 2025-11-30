package com.example.expressora.recognition.tflite

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.expressora.recognition.di.RecognitionProvider
import com.example.expressora.recognition.model.GlossEvent
import com.example.expressora.recognition.model.RecognitionResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class TfLiteRecognitionEngineTest {

    /** ---------------------------------------------
     *  TEST 1 — Placeholder Model Error Event Test
     *  --------------------------------------------- */
    @Test
    fun placeholderModelProducesErrorEvent() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        val engine = TfLiteRecognitionEngine(
            context = context,
            modelAsset = "expressora_unified_v2.tflite",
            labelAsset = "expressora_labels.json",
            featureDim = 126
        )

        engine.start()
        engine.onLandmarks(FloatArray(126) { 0f })

        val event = withTimeout(2_000) {
            engine.events.first { it !is GlossEvent.Idle }
        }

        assertTrue(event is GlossEvent.Error || event is GlossEvent.InProgress)
    }

    /** ---------------------------------------------
     *  TEST 2 — LSTM Inference Test (30x237 sequence)
     *  --------------------------------------------- */
    @Test
    fun testLstmInference() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        // Initialize engine using DI
        val engine = RecognitionProvider.provideEngine(context) as TfLiteRecognitionEngine

        engine.start()

        // LSTM input format: [1, 30, 237] float32
        val bufferSize = 1 * 30 * 237 * 4
        val buffer = ByteBuffer.allocateDirect(bufferSize)
            .order(ByteOrder.nativeOrder())

        val random = Random(42)
        while (buffer.hasRemaining()) {
            buffer.putFloat(random.nextFloat() * 2f - 1f)
        }
        buffer.rewind()

        assertEquals(0, buffer.position())
        assertEquals(bufferSize, buffer.capacity())
        assertEquals(bufferSize, buffer.remaining())

        val inferenceStart = System.currentTimeMillis()

        try {
            engine.onLandmarksSequence(buffer)

            val result = withTimeout(5_000) {
                engine.results.first { it != null }
            }

            val duration = System.currentTimeMillis() - inferenceStart

            assertNotNull("Recognition result should not be null", result)
            assertTrue("Result should be a RecognitionResult", result is RecognitionResult)

            val rr = result as RecognitionResult
            assertNotNull(rr.glossLabel)
            assertTrue(rr.glossConf in 0f..1f)

            android.util.Log.i(
                "TfLiteRecognitionEngineTest",
                "LSTM inference completed in ${duration}ms"
            )
            android.util.Log.d(
                "TfLiteRecognitionEngineTest",
                "Result: label='${rr.glossLabel}', confidence=${rr.glossConf}"
            )

            assertTrue("Inference should complete in < 2 seconds", duration < 2000)

        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - inferenceStart
            android.util.Log.e(
                "TfLiteRecognitionEngineTest",
                "LSTM inference failed after ${duration}ms: ${e.message}",
                e
            )
            fail("LSTM inference should not throw exception: ${e.message}")
        }
    }
}
