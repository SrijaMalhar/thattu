package com.srijamalhar.thattu.core.model

import com.srijamalhar.thattu.core.acoustic.TapFeatures
import com.srijamalhar.thattu.core.acoustic.TapVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinearTapModelTest {

    private fun resource(path: String) = javaClass.getResource(path)!!.readText()

    private val model = LinearTapModel.fromJson(resource("/parity/tap_model.json"))

    private fun features(centroid: Double, peak: Double, low: Double, decay: Double, snr: Double = 40.0) =
        TapFeatures(peak = 0.4, centroidHz = centroid, peakHz = peak, lowBandRatio = low, decayMs = decay, snrDb = snr, clipped = false)

    @Test
    fun kotlinMatchesPythonOnEveryFixtureRow() {
        val rows = resource("/parity/tap_cases.csv").lines().drop(1).filter { it.isNotBlank() }
        assertTrue(rows.size >= 20)
        for (row in rows) {
            val (c, p, l, d, expected) = row.split(",").map { it.toDouble() }
            assertEquals(expected, model.hollowProbability(features(c, p, l, d)), 1e-12)
        }
    }

    @Test
    fun modelScorerGatesOnMeasurementConfidence() {
        val scorer = ModelScorer(model)
        assertEquals(TapVerdict.HOLLOW, scorer.assess(features(900.0, 650.0, 0.8, 40.0)).verdict)
        assertEquals(TapVerdict.SOLID, scorer.assess(features(3300.0, 2800.0, 0.05, 5.0)).verdict)
        assertEquals(TapVerdict.RETAKE, scorer.assess(features(900.0, 650.0, 0.8, 40.0, snr = 5.0)).verdict)
    }

    @Test(expected = IllegalArgumentException::class)
    fun wrongFeatureOrderIsRejected() {
        LinearTapModel(listOf("decay_ms", "peak_hz", "low_band_ratio", "centroid_hz"), DoubleArray(4) { 0.0 }, DoubleArray(4) { 1.0 }, DoubleArray(4), 0.0)
    }

    @Test
    fun jsonReaderHandlesTheBasics() {
        val v = MiniJson.parse("""{"a": [1, -2.5e1, true, null], "b": "x\"yA"}""") as Map<*, *>
        assertEquals(listOf(1.0, -25.0, true, null), v["a"])
        assertEquals("x\"yA", v["b"])
    }
}
