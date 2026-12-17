package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val displayTitle: String) {
    ELDERLY("Yaşlı Kullanıcı"),
    FAMILY("Aile Üyesi");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: ELDERLY
    }
}

enum class SensitivityLevel(
    val displayTitle: String,
    val description: String,
    val accelerationThreshold: Float
) {
    LOW("Düşük Hassasiyet", "Yalnızca belirgin hareketleri sayar (en az yanlış alarm).", 1.6f),
    MEDIUM("Orta Hassasiyet", "Günlük ev içi yürüyüş ve hareketler için dengeli ayar.", 1.1f),
    HIGH("Yüksek Hassasiyet", "Hafif telefon hareketlerini de algılar.", 0.65f);

    companion object {
        fun fromRaw(raw: String?): SensitivityLevel =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class MobilityState(val displayLabel: String) {
    ACTIVE("Hareketli / Güvende"),
    IDLE_WARNING("Hareketsiz Bekleniyor"),
    CHECK_IN_SENT("Kontrol Bildirimi Gönderildi"),
    ALERT_TRIGGERED("Yanıt Alınamadı - Aileye Bildirildi"),
    PAUSED("Takip Duraklatıldı");

    companion object {
        fun fromRaw(raw: String?): MobilityState =
            entries.firstOrNull { it.name == raw } ?: PAUSED
    }
}

enum class MedicationLogStatus(val displayLabel: String) {
    TAKEN("Alındı"),
    MISSED("Kaçırıldı"),
    PENDING("Bekliyor");

    companion object {
        fun fromRaw(raw: String?): MedicationLogStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class CareEventType {
    CHECK_IN_SENT,
    RESPONDED_OK,
    FAMILY_ALERT_INACTIVITY,
    MEDICATION_TAKEN,
    MEDICATION_MISSED,
    MONITORING_STARTED,
    MONITORING_STOPPED;

    companion object {
        fun fromRaw(raw: String?): CareEventType =
            entries.firstOrNull { it.name == raw } ?: CHECK_IN_SENT
    }
}

enum class EventSeverity {
    INFO,
    WARNING,
    ALERT;

    companion object {
        fun fromRaw(raw: String?): EventSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = UserRole.ELDERLY.name,
    val pairingCode: String? = null,
    val linkedElderId: String? = null,
    val linkedElderName: String? = null,
    val relationLabel: String? = null,
    val caregiverUids: List<String> = emptyList(),
    val inactivityThresholdMinutes: Long = 30L,
    val responseTimeoutSeconds: Long = 60L,
    val sensitivityLevel: String = SensitivityLevel.MEDIUM.name,
    val monitoringEnabled: Boolean = false,
    val highContrastMode: Boolean = false,
    val largeTextMode: Boolean = true,
    val darkThemeMode: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): UserRole = UserRole.fromRaw(role)
    fun sensitivityEnum(): SensitivityLevel = SensitivityLevel.fromRaw(sensitivityLevel)

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "displayName" to displayName.take(60),
        "email" to email.take(120),
        "role" to role,
        "pairingCode" to pairingCode,
        "linkedElderId" to linkedElderId,
        "linkedElderName" to linkedElderName?.take(60),
        "relationLabel" to relationLabel?.take(40),
        "caregiverUids" to caregiverUids.take(10),
        "inactivityThresholdMinutes" to inactivityThresholdMinutes.coerceIn(1L, 720L),
        "responseTimeoutSeconds" to responseTimeoutSeconds.coerceIn(15L, 600L),
        "sensitivityLevel" to sensitivityLevel,
        "monitoringEnabled" to monitoringEnabled,
        "highContrastMode" to highContrastMode,
        "largeTextMode" to largeTextMode,
        "darkThemeMode" to darkThemeMode,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
@IgnoreExtraProperties
data class PairingCodeDoc(
    @DocumentId val id: String = "",
    val code: String = "",
    val elderId: String = "",
    val elderName: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CaregiverLink(
    @DocumentId val id: String = "",
    val elderId: String = "",
    val familyUid: String = "",
    val familyName: String = "",
    val familyEmail: String = "",
    val relationLabel: String = "",
    val pairingCode: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MobilityStatus(
    @DocumentId val id: String = "",
    val elderId: String = "",
    val monitoringActive: Boolean = false,
    val state: String = MobilityState.PAUSED.name,
    val lastMotionEpochMs: Long = 0L,
    val lastMagnitudeDelta: Double = 0.0,
    val pendingCheckInId: String? = null,
    val pendingCheckInExpiresAtMs: Long? = null,
    val authorizedUids: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun stateEnum(): MobilityState = MobilityState.fromRaw(state)
}

@Keep
@IgnoreExtraProperties
data class Medication(
    @DocumentId val id: String = "",
    val elderId: String = "",
    val name: String = "",
    val dosage: String = "",
    val hour: Long = 9L,
    val minute: Long = 0L,
    val dailyRepeat: Boolean = true,
    val active: Boolean = true,
    val notes: String = "",
    val authorizedUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun formattedTime(): String = "%02d:%02d".format(hour.toInt(), minute.toInt())
}

@Keep
@IgnoreExtraProperties
data class MedicationLog(
    @DocumentId val id: String = "",
    val elderId: String = "",
    val medicationId: String = "",
    val medicationName: String = "",
    val scheduledHour: Long = 0L,
    val scheduledMinute: Long = 0L,
    val scheduledDateKey: String = "",
    val status: String = MedicationLogStatus.PENDING.name,
    val takenAtEpochMs: Long? = null,
    val authorizedUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): MedicationLogStatus = MedicationLogStatus.fromRaw(status)
    fun formattedScheduledTime(): String = "%02d:%02d".format(scheduledHour.toInt(), scheduledMinute.toInt())
}

@Keep
@IgnoreExtraProperties
data class MobilityEvent(
    @DocumentId val id: String = "",
    val elderId: String = "",
    val elderName: String = "",
    val eventType: String = CareEventType.CHECK_IN_SENT.name,
    val severity: String = EventSeverity.INFO.name,
    val title: String = "",
    val message: String = "",
    val acknowledgedByFamily: Boolean = false,
    val eventEpochMs: Long = 0L,
    val authorizedUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun eventTypeEnum(): CareEventType = CareEventType.fromRaw(eventType)
    fun severityEnum(): EventSeverity = EventSeverity.fromRaw(severity)
}
