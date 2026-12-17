package com.example.service

import com.example.data.model.SensitivityLevel
import kotlin.math.sqrt

/**
 * Pure, deterministic accelerometer motion analyzer using a gravity low-pass filter
 * to isolate linear acceleration and suppress single-bump false positives.
 */
class MotionAnalyzer(
    private val alpha: Float = 0.8f
) {
    private val gravity = FloatArray(3)
    private var initialized = false
    private var consecutiveHits = 0
    private var lastHitMs = 0L

    data class AnalysisResult(
        val linearMagnitude: Float,
        val meaningfulMotionDetected: Boolean
    )

    fun processSample(
        x: Float,
        y: Float,
        z: Float,
        sensitivity: SensitivityLevel,
        timestampMs: Long
    ): AnalysisResult {
        if (!initialized) {
            gravity[0] = x
            gravity[1] = y
            gravity[2] = z
            initialized = true
            return AnalysisResult(0f, false)
        }

        gravity[0] = alpha * gravity[0] + (1f - alpha) * x
        gravity[1] = alpha * gravity[1] + (1f - alpha) * y
        gravity[2] = alpha * gravity[2] + (1f - alpha) * z

        val lx = x - gravity[0]
        val ly = y - gravity[1]
        val lz = z - gravity[2]

        val magnitude = sqrt(lx * lx + ly * ly + lz * lz)
        val threshold = sensitivity.accelerationThreshold

        val isMeaningful = when {
            magnitude >= threshold * 1.6f -> {
                consecutiveHits = 0
                lastHitMs = timestampMs
                true
            }
            magnitude >= threshold -> {
                if (timestampMs - lastHitMs <= 4_000L) {
                    consecutiveHits++
                } else {
                    consecutiveHits = 1
                }
                lastHitMs = timestampMs
                if (consecutiveHits >= 2) {
                    consecutiveHits = 0
                    true
                } else {
                    false
                }
            }
            else -> {
                if (timestampMs - lastHitMs > 5_000L) {
                    consecutiveHits = 0
                }
                false
            }
        }

        return AnalysisResult(
            linearMagnitude = magnitude,
            meaningfulMotionDetected = isMeaningful
        )
    }

    fun reset() {
        initialized = false
        consecutiveHits = 0
        lastHitMs = 0L
        gravity.fill(0f)
    }
}
