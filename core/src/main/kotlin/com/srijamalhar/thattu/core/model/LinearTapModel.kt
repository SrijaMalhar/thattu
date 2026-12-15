package com.srijamalhar.thattu.core.model

import com.srijamalhar.thattu.core.acoustic.HollowScorer
import com.srijamalhar.thattu.core.acoustic.TapAssessment
import com.srijamalhar.thattu.core.acoustic.TapFeatures
import com.srijamalhar.thattu.core.acoustic.TapVerdict
import kotlin.math.exp
import kotlin.math.ln

/**
 * The tap classifier trained in `ml/` and exported as JSON: a standard scaler followed by logistic regression.
 * The arithmetic here is exactly `thattu_ml.train.probability`, so the phone and the trainer agree.
 */
class LinearTapModel(
    val features: List<String>,
    private val mean: DoubleArray,
    private val scale: DoubleArray,
    private val coef: DoubleArray,
    private val intercept: Double,
) {
    init {
        require(features == FEATURES) { "model expects features $features, this build computes $FEATURES" }
        require(mean.size == FEATURES.size && scale.size == FEATURES.size && coef.size == FEATURES.size) {
            "model weights must have ${FEATURES.size} entries"
        }
        require(scale.all { it > 0 }) { "model scale must be positive" }
    }

    fun hollowProbability(tap: TapFeatures): Double {
        val v = vector(tap)
        var z = intercept
        for (i in v.indices) z += (v[i] - mean[i]) / scale[i] * coef[i]
        return 1.0 / (1.0 + exp(-z))
    }

    companion object {
        /** Order and transforms match `TapFeatures.vector()` in ml/thattu_ml/features.py. */
        val FEATURES = listOf("centroid_hz", "peak_hz", "low_band_ratio", "decay_ms")

        fun vector(t: TapFeatures) = doubleArrayOf(
            ln(t.centroidHz.coerceAtLeast(50.0)),
            ln(t.peakHz.coerceAtLeast(50.0)),
            t.lowBandRatio,
            ln(t.decayMs.coerceAtLeast(0.5)),
        )

        fun fromJson(json: String): LinearTapModel {
            val root = MiniJson.parse(json) as? Map<*, *> ?: error("model JSON must be an object")
            require((root["version"] as? Double) == 1.0) { "unsupported model version ${root["version"]}" }
            fun doubles(key: String) = (root[key] as? List<*>)?.map { (it as Number).toDouble() }?.toDoubleArray()
                ?: error("model JSON is missing '$key'")
            return LinearTapModel(
                features = (root["features"] as? List<*>)?.map { it as String } ?: error("model JSON is missing 'features'"),
                mean = doubles("mean"),
                scale = doubles("scale"),
                coef = doubles("coef"),
                intercept = (root["intercept"] as? Number)?.toDouble() ?: error("model JSON is missing 'intercept'"),
            )
        }
    }
}

/** Uses the trained model for the verdict and keeps the same measurement-confidence gate as the baseline scorer. */
class ModelScorer(
    private val model: LinearTapModel,
    private val hollowAbove: Double = 0.7,
    private val solidBelow: Double = 0.3,
    private val minMeasurementConfidence: Double = 0.4,
) {
    fun assess(tap: TapFeatures): TapAssessment {
        val p = model.hollowProbability(tap)
        val m = HollowScorer.measurementConfidence(tap)
        val verdict = when {
            m < minMeasurementConfidence -> TapVerdict.RETAKE
            p >= hollowAbove -> TapVerdict.HOLLOW
            p <= solidBelow -> TapVerdict.SOLID
            else -> TapVerdict.UNCERTAIN
        }
        return TapAssessment(verdict, p, m)
    }
}
