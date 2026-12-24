package com.voltikhealth.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class IntensityTest {
    @Test fun `limits at 64 and 77 percent of 220 minus the age`() {
        fun at(bpm: Int) = estimateIntensity(bpm, age = 20, usual = Intensity.Light) // maximum 200
        assertEquals(Intensity.Light, at(127))
        assertEquals(Intensity.Moderate, at(128))
        assertEquals(Intensity.Moderate, at(153))
        assertEquals(Intensity.Vigorous, at(154))
    }

    @Test fun `without a heart rate or an age, the usual effort of the exercise`() {
        assertEquals(Intensity.Vigorous, estimateIntensity(null, 50, Intensity.Vigorous))
        assertEquals(Intensity.Light, estimateIntensity(150, null, Intensity.Light))
        assertEquals(Intensity.Light, estimateIntensity(150, 0, Intensity.Light))
    }
}
