package com.example

import com.example.data.model.SensitivityLevel
import com.example.service.MotionAnalyzer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionAnalyzerTest {

    @Test
    fun `initial gravity baseline sample does not falsely trigger motion`() {
        val analyzer = MotionAnalyzer()
        val result = analyzer.processSample(0f, 0f, 9.81f, SensitivityLevel.MEDIUM, 1000L)
        assertFalse(result.meaningfulMotionDetected)
    }

    @Test
    fun `stationary noise below threshold does not trigger motion`() {
        val analyzer = MotionAnalyzer()
        analyzer.processSample(0f, 0f, 9.81f, SensitivityLevel.MEDIUM, 1000L)
        val result = analyzer.processSample(0.05f, 0.04f, 9.82f, SensitivityLevel.MEDIUM, 1500L)
        assertFalse(result.meaningfulMotionDetected)
    }

    @Test
    fun `single brief bump at threshold is suppressed to prevent false alarms`() {
        val analyzer = MotionAnalyzer()
        analyzer.processSample(0f, 0f, 9.81f, SensitivityLevel.MEDIUM, 1000L)
        // gravity[0] becomes 0.2 * 1.6 = 0.32 -> linear delta = 1.6 - 0.32 = 1.28 (between 1.1 and 1.76)
        val first = analyzer.processSample(1.6f, 0f, 9.81f, SensitivityLevel.MEDIUM, 1500L)
        assertFalse(first.meaningfulMotionDetected)
    }

    @Test
    fun `sustained walking motion triggers meaningful motion`() {
        val analyzer = MotionAnalyzer()
        analyzer.processSample(0f, 0f, 9.81f, SensitivityLevel.MEDIUM, 1000L)
        analyzer.processSample(6.5f, 0f, 9.81f, SensitivityLevel.MEDIUM, 1500L)
        val second = analyzer.processSample(7.0f, 1.0f, 9.81f, SensitivityLevel.MEDIUM, 2000L)
        assertTrue(second.meaningfulMotionDetected)
    }

    @Test
    fun `high sensitivity detects gentler movement than low sensitivity`() {
        val highAnalyzer = MotionAnalyzer()
        val lowAnalyzer = MotionAnalyzer()
        highAnalyzer.processSample(0f, 0f, 9.81f, SensitivityLevel.HIGH, 1000L)
        lowAnalyzer.processSample(0f, 0f, 9.81f, SensitivityLevel.LOW, 1000L)

        highAnalyzer.processSample(4.0f, 0f, 9.81f, SensitivityLevel.HIGH, 1500L)
        val highResult = highAnalyzer.processSample(4.0f, 0f, 9.81f, SensitivityLevel.HIGH, 2000L)

        lowAnalyzer.processSample(4.0f, 0f, 9.81f, SensitivityLevel.LOW, 1500L)
        val lowResult = lowAnalyzer.processSample(4.0f, 0f, 9.81f, SensitivityLevel.LOW, 2000L)

        assertTrue(highResult.meaningfulMotionDetected)
        assertFalse(lowResult.meaningfulMotionDetected)
    }
}
