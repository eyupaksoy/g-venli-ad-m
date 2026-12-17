package com.example

import com.example.data.model.Medication
import com.example.data.model.MedicationLogStatus
import com.example.data.model.MobilityState
import com.example.data.model.SensitivityLevel
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.CareRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CareModelsAndFormattingTest {

    @Test
    fun `pairing code generator produces 6-char uppercase alphanumeric codes`() {
        val regex = Regex("^[A-Z0-9]{6}$")
        repeat(20) {
            val code = CareRepository.generatePairingCodeString()
            assertTrue("Generated code '$code' must match ^[A-Z0-9]{6}$", regex.matches(code))
        }
    }

    @Test
    fun `user profile toCreateMap omits null optional fields and excludes document id`() {
        val profile = UserProfile(
            id = "uid_123",
            userId = "uid_123",
            displayName = "Ayşe Teyze",
            email = "ayse@example.com",
            role = UserRole.ELDERLY.name,
            pairingCode = "K7M9P2",
            linkedElderId = null,
            linkedElderName = null,
            relationLabel = null,
            inactivityThresholdMinutes = 999L,
            responseTimeoutSeconds = 5L
        )
        val map = profile.toCreateMap()
        assertFalse("Must never write DocumentId 'id' field", map.containsKey("id"))
        assertFalse("Must omit null linkedElderId", map.containsKey("linkedElderId"))
        assertFalse("Must omit null linkedElderName", map.containsKey("linkedElderName"))
        assertFalse("Must omit null relationLabel", map.containsKey("relationLabel"))
        assertEquals(720L, map["inactivityThresholdMinutes"])
        assertEquals(15L, map["responseTimeoutSeconds"])
    }

    @Test
    fun `enum deserialization safely falls back on unknown legacy values`() {
        assertEquals(UserRole.ELDERLY, UserRole.fromRaw("UNKNOWN_ROLE"))
        assertEquals(SensitivityLevel.MEDIUM, SensitivityLevel.fromRaw("INVALID"))
        assertEquals(MobilityState.PAUSED, MobilityState.fromRaw(null))
        assertEquals(MedicationLogStatus.PENDING, MedicationLogStatus.fromRaw("UNKNOWN"))
    }

    @Test
    fun `medication time formatting pads single digit hours and minutes`() {
        val med = Medication(name = "İlaç", hour = 8L, minute = 5L)
        assertEquals("08:05", med.formattedTime())
    }
}
