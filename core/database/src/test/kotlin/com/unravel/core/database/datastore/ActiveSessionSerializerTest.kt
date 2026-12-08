package com.unravel.core.database.datastore

import androidx.datastore.core.CorruptionException
import com.unravel.core.database.model.ActiveSessionPreferences
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ActiveSessionSerializerTest {

    @Test
    fun defaultValueReturnsBlankActiveSession() {
        val defaultVal = ActiveSessionSerializer.defaultValue
        assertEquals("", defaultVal.algorithmId)
        assertEquals(0, defaultVal.stepIndex)
        assertEquals(1.0f, defaultVal.playbackSpeed, 0.001f)
        assertEquals("", defaultVal.datasetJson)
        assertEquals(0L, defaultVal.timestampEpochMs)
    }

    @Test
    fun roundtripSerializationPreservesExactFields() = runTest {
        val original = ActiveSessionPreferences(
            algorithmId = "quick_sort",
            stepIndex = 42,
            playbackSpeed = 2.5f,
            datasetJson = "{\"items\":[5,2,9,1]}",
            timestampEpochMs = 1718000000000L
        )

        val output = ByteArrayOutputStream()
        ActiveSessionSerializer.writeTo(original, output)

        val input = ByteArrayInputStream(output.toByteArray())
        val decoded = ActiveSessionSerializer.readFrom(input)

        assertEquals(original, decoded)
    }

    @Test
    fun readingFromEmptyStreamReturnsDefaultValue() = runTest {
        val input = ByteArrayInputStream(ByteArray(0))
        val decoded = ActiveSessionSerializer.readFrom(input)
        assertEquals(ActiveSessionSerializer.defaultValue, decoded)
    }

    @Test
    fun readingCorruptedDataThrowsCorruptionException() {
        val corruptedInput = ByteArrayInputStream("not-valid-json-payload-{{{".toByteArray())
        var caughtException = false
        runBlocking {
            try {
                ActiveSessionSerializer.readFrom(corruptedInput)
            } catch (e: CorruptionException) {
                caughtException = true
            }
        }
        assertTrue("Expected CorruptionException was not thrown", caughtException)
    }

    @Test
    fun legacyV060PayloadDeserializesCleanlyWithV2Defaults() = runTest {
        val legacyJson = """
            {"algorithmId":"binary_search","stepIndex":7,"playbackSpeed":1.5,"datasetJson":"[10,20,30]","timestampEpochMs":1718000000000}
        """.trimIndent()

        val decoded = ActiveSessionSerializer.readFrom(ByteArrayInputStream(legacyJson.toByteArray()))

        assertEquals("binary_search", decoded.algorithmId)
        assertEquals(7, decoded.stepIndex)
        assertEquals(1.5f, decoded.playbackSpeed, 0.001f)
        assertEquals("[10,20,30]", decoded.datasetJson)
        assertEquals(1718000000000L, decoded.timestampEpochMs)

        // V2 additive defaults
        assertEquals("", decoded.selectedVariantId)
        assertEquals("PLAIN_LOGIC", decoded.codeLanguageMode)
        assertFalse(decoded.hasCompletedOnboarding)
        assertFalse(decoded.freeExplorationUnlocked)
    }

    @Test
    fun v2LearnabilityPreferencesRoundtripPreservesAllFields() = runTest {
        val original = ActiveSessionPreferences(
            algorithmId = "dijkstra_astar",
            stepIndex = 12,
            playbackSpeed = 2.0f,
            datasetJson = "{}",
            timestampEpochMs = 1720000000000L,
            selectedVariantId = "astar_manhattan",
            codeLanguageMode = "KOTLIN",
            hasCompletedOnboarding = true,
            freeExplorationUnlocked = true
        )

        val output = ByteArrayOutputStream()
        ActiveSessionSerializer.writeTo(original, output)
        val decoded = ActiveSessionSerializer.readFrom(ByteArrayInputStream(output.toByteArray()))

        assertEquals(original, decoded)
    }

    @Test
    fun legacyV080PayloadDeserializesCleanlyWithV3Defaults() = runTest {
        val legacyV080Json = """
            {"algorithmId":"quick_sort","stepIndex":5,"playbackSpeed":1.0,"datasetJson":"[9,3,7]","timestampEpochMs":1720000000000,"selectedVariantId":"quicksort_lomuto","codeLanguageMode":"KOTLIN","hasCompletedOnboarding":true,"freeExplorationUnlocked":true}
        """.trimIndent()

        val decoded = ActiveSessionSerializer.readFrom(ByteArrayInputStream(legacyV080Json.toByteArray()))

        assertEquals("quick_sort", decoded.algorithmId)
        assertEquals("quicksort_lomuto", decoded.selectedVariantId)
        assertEquals("KOTLIN", decoded.codeLanguageMode)
        assertTrue(decoded.hasCompletedOnboarding)
        assertTrue(decoded.freeExplorationUnlocked)

        // WP-94 V3 additive defaults
        assertEquals("EVERYDAY", decoded.experienceLens)
        assertFalse(decoded.calmMotionEnabled)
        assertTrue(decoded.colorBlindSymbolsEnabled)
        assertTrue(decoded.hapticsEnabled)
    }

    @Test
    fun v3AccessibilityAndLensPreferencesRoundtripPreservesAllFields() = runTest {
        val original = ActiveSessionPreferences(
            algorithmId = "avl_rotations",
            stepIndex = 4,
            playbackSpeed = 1.25f,
            datasetJson = "{}",
            timestampEpochMs = 1725000000000L,
            selectedVariantId = "avl_lr",
            codeLanguageMode = "PLAIN_LOGIC",
            hasCompletedOnboarding = true,
            freeExplorationUnlocked = false,
            experienceLens = "TECHNICAL_CODE",
            calmMotionEnabled = true,
            colorBlindSymbolsEnabled = false,
            hapticsEnabled = false
        )

        val output = ByteArrayOutputStream()
        ActiveSessionSerializer.writeTo(original, output)
        val decoded = ActiveSessionSerializer.readFrom(ByteArrayInputStream(output.toByteArray()))

        assertEquals(original, decoded)
    }
}
