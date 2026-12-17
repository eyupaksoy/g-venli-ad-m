package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.MobilityState
import com.example.data.model.SensitivityLevel
import com.example.data.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.careDataStore: DataStore<Preferences> by preferencesDataStore(name = "guvenli_adim_local_store")

data class LocalMonitoringSnapshot(
    val elderId: String = "",
    val elderName: String = "",
    val role: UserRole = UserRole.ELDERLY,
    val linkedElderId: String = "",
    val monitoringEnabled: Boolean = false,
    val thresholdMinutes: Long = 30L,
    val responseTimeoutSeconds: Long = 60L,
    val sensitivityLevel: SensitivityLevel = SensitivityLevel.MEDIUM,
    val lastMotionEpochMs: Long = System.currentTimeMillis(),
    val mobilityState: MobilityState = MobilityState.PAUSED,
    val pendingCheckInId: String = "",
    val pendingCheckInExpiresAtMs: Long = 0L,
    val caregiverUids: List<String> = emptyList(),
    val lastAlertSentAtMs: Long = 0L
)

data class CachedMedicationAlarm(
    val id: String,
    val elderId: String,
    val name: String,
    val dosage: String,
    val hour: Int,
    val minute: Int,
    val dailyRepeat: Boolean,
    val active: Boolean,
    val notes: String,
    val authorizedUids: List<String>
)

class LocalCareStore(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.careDataStore

    val monitoringFlow: Flow<LocalMonitoringSnapshot> = dataStore.data.map { prefs ->
        LocalMonitoringSnapshot(
            elderId = prefs[KEY_ELDER_ID] ?: "",
            elderName = prefs[KEY_ELDER_NAME] ?: "Kullanıcı",
            role = UserRole.fromRaw(prefs[KEY_ROLE]),
            linkedElderId = prefs[KEY_LINKED_ELDER_ID] ?: "",
            monitoringEnabled = prefs[KEY_MONITORING_ENABLED] ?: false,
            thresholdMinutes = prefs[KEY_THRESHOLD_MINUTES] ?: 30L,
            responseTimeoutSeconds = prefs[KEY_RESPONSE_TIMEOUT_SECONDS] ?: 60L,
            sensitivityLevel = SensitivityLevel.fromRaw(prefs[KEY_SENSITIVITY_LEVEL]),
            lastMotionEpochMs = prefs[KEY_LAST_MOTION_MS] ?: System.currentTimeMillis(),
            mobilityState = MobilityState.fromRaw(prefs[KEY_MOBILITY_STATE]),
            pendingCheckInId = prefs[KEY_PENDING_CHECKIN_ID] ?: "",
            pendingCheckInExpiresAtMs = prefs[KEY_PENDING_CHECKIN_EXPIRES_MS] ?: 0L,
            caregiverUids = parseStringList(prefs[KEY_CAREGIVER_UIDS]),
            lastAlertSentAtMs = prefs[KEY_LAST_ALERT_SENT_MS] ?: 0L
        )
    }

    val elderHelpTourSeenFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_ELDER_HELP_TOUR_SEEN] ?: false
    }

    suspend fun setElderHelpTourSeen(seen: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ELDER_HELP_TOUR_SEEN] = seen
        }
    }

    suspend fun getMonitoringSnapshot(): LocalMonitoringSnapshot = monitoringFlow.first()

    suspend fun updateUserSession(
        elderId: String,
        elderName: String,
        role: UserRole,
        linkedElderId: String?,
        caregiverUids: List<String>,
        thresholdMinutes: Long,
        responseTimeoutSeconds: Long,
        sensitivityLevel: SensitivityLevel,
        monitoringEnabled: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_ELDER_ID] = elderId
            prefs[KEY_ELDER_NAME] = elderName
            prefs[KEY_ROLE] = role.name
            prefs[KEY_LINKED_ELDER_ID] = linkedElderId ?: ""
            prefs[KEY_CAREGIVER_UIDS] = JSONArray(caregiverUids).toString()
            prefs[KEY_THRESHOLD_MINUTES] = thresholdMinutes.coerceIn(1L, 720L)
            prefs[KEY_RESPONSE_TIMEOUT_SECONDS] = responseTimeoutSeconds.coerceIn(15L, 600L)
            prefs[KEY_SENSITIVITY_LEVEL] = sensitivityLevel.name
            prefs[KEY_MONITORING_ENABLED] = monitoringEnabled
        }
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_MONITORING_ENABLED] = enabled
            if (enabled) {
                prefs[KEY_LAST_MOTION_MS] = System.currentTimeMillis()
                prefs[KEY_MOBILITY_STATE] = MobilityState.ACTIVE.name
                prefs[KEY_PENDING_CHECKIN_ID] = ""
                prefs[KEY_PENDING_CHECKIN_EXPIRES_MS] = 0L
            } else {
                prefs[KEY_MOBILITY_STATE] = MobilityState.PAUSED.name
                prefs[KEY_PENDING_CHECKIN_ID] = ""
                prefs[KEY_PENDING_CHECKIN_EXPIRES_MS] = 0L
            }
        }
    }

    suspend fun recordMotionDetected(epochMs: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_MOTION_MS] = epochMs
            val currentState = MobilityState.fromRaw(prefs[KEY_MOBILITY_STATE])
            if (currentState == MobilityState.IDLE_WARNING || currentState == MobilityState.PAUSED) {
                prefs[KEY_MOBILITY_STATE] = MobilityState.ACTIVE.name
            }
        }
    }

    suspend fun setPendingCheckIn(checkInId: String, expiresAtMs: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_MOBILITY_STATE] = MobilityState.CHECK_IN_SENT.name
            prefs[KEY_PENDING_CHECKIN_ID] = checkInId
            prefs[KEY_PENDING_CHECKIN_EXPIRES_MS] = expiresAtMs
        }
    }

    suspend fun resolveCheckInOkay(nowMs: Long = System.currentTimeMillis()) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_MOTION_MS] = nowMs
            prefs[KEY_MOBILITY_STATE] = MobilityState.ACTIVE.name
            prefs[KEY_PENDING_CHECKIN_ID] = ""
            prefs[KEY_PENDING_CHECKIN_EXPIRES_MS] = 0L
        }
    }

    suspend fun markAlertTriggered(nowMs: Long = System.currentTimeMillis()) {
        dataStore.edit { prefs ->
            prefs[KEY_MOBILITY_STATE] = MobilityState.ALERT_TRIGGERED.name
            prefs[KEY_LAST_ALERT_SENT_MS] = nowMs
        }
    }

    suspend fun saveCachedMedications(medications: List<CachedMedicationAlarm>) {
        val array = JSONArray()
        medications.forEach { med ->
            array.put(
                JSONObject().apply {
                    put("id", med.id)
                    put("elderId", med.elderId)
                    put("name", med.name)
                    put("dosage", med.dosage)
                    put("hour", med.hour)
                    put("minute", med.minute)
                    put("dailyRepeat", med.dailyRepeat)
                    put("active", med.active)
                    put("notes", med.notes)
                    put("authorizedUids", JSONArray(med.authorizedUids))
                }
            )
        }
        dataStore.edit { prefs ->
            prefs[KEY_CACHED_MEDICATIONS_JSON] = array.toString()
        }
    }

    suspend fun getCachedMedications(): List<CachedMedicationAlarm> {
        val raw = dataStore.data.first()[KEY_CACHED_MEDICATIONS_JSON] ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val uidsArr = obj.optJSONArray("authorizedUids") ?: JSONArray()
                    val uids = buildList {
                        for (j in 0 until uidsArr.length()) {
                            add(uidsArr.getString(j))
                        }
                    }
                    add(
                        CachedMedicationAlarm(
                            id = obj.getString("id"),
                            elderId = obj.getString("elderId"),
                            name = obj.getString("name"),
                            dosage = obj.optString("dosage", ""),
                            hour = obj.getInt("hour"),
                            minute = obj.getInt("minute"),
                            dailyRepeat = obj.optBoolean("dailyRepeat", true),
                            active = obj.optBoolean("active", true),
                            notes = obj.optString("notes", ""),
                            authorizedUids = uids
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun markTakenDateForMedication(medicationId: String, dateKey: String) {
        dataStore.edit { prefs ->
            val current = runCatching {
                JSONObject(prefs[KEY_TAKEN_DATES_JSON] ?: "{}")
            }.getOrDefault(JSONObject())
            current.put(medicationId, dateKey)
            prefs[KEY_TAKEN_DATES_JSON] = current.toString()
        }
    }

    suspend fun getTakenDateForMedication(medicationId: String): String? {
        val raw = dataStore.data.first()[KEY_TAKEN_DATES_JSON] ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            if (obj.has(medicationId)) obj.getString(medicationId) else null
        }.getOrNull()
    }

    suspend fun getLastSeenFamilyEventMs(): Long {
        return dataStore.data.first()[KEY_LAST_SEEN_FAMILY_EVENT_MS] ?: 0L
    }

    suspend fun setLastSeenFamilyEventMs(epochMs: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_SEEN_FAMILY_EVENT_MS] = epochMs
        }
    }

    suspend fun clearSession() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_ELDER_ID)
            prefs.remove(KEY_ELDER_NAME)
            prefs.remove(KEY_LINKED_ELDER_ID)
            prefs[KEY_MONITORING_ENABLED] = false
            prefs[KEY_MOBILITY_STATE] = MobilityState.PAUSED.name
            prefs[KEY_PENDING_CHECKIN_ID] = ""
            prefs[KEY_PENDING_CHECKIN_EXPIRES_MS] = 0L
        }
    }

    private fun parseStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getString(i))
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val KEY_ELDER_ID = stringPreferencesKey("elder_id")
        private val KEY_ELDER_NAME = stringPreferencesKey("elder_name")
        private val KEY_ROLE = stringPreferencesKey("user_role")
        private val KEY_LINKED_ELDER_ID = stringPreferencesKey("linked_elder_id")
        private val KEY_MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        private val KEY_THRESHOLD_MINUTES = longPreferencesKey("threshold_minutes")
        private val KEY_RESPONSE_TIMEOUT_SECONDS = longPreferencesKey("response_timeout_seconds")
        private val KEY_SENSITIVITY_LEVEL = stringPreferencesKey("sensitivity_level")
        private val KEY_LAST_MOTION_MS = longPreferencesKey("last_motion_ms")
        private val KEY_MOBILITY_STATE = stringPreferencesKey("mobility_state")
        private val KEY_PENDING_CHECKIN_ID = stringPreferencesKey("pending_checkin_id")
        private val KEY_PENDING_CHECKIN_EXPIRES_MS = longPreferencesKey("pending_checkin_expires_ms")
        private val KEY_CAREGIVER_UIDS = stringPreferencesKey("caregiver_uids")
        private val KEY_LAST_ALERT_SENT_MS = longPreferencesKey("last_alert_sent_ms")
        private val KEY_CACHED_MEDICATIONS_JSON = stringPreferencesKey("cached_medications_json")
        private val KEY_TAKEN_DATES_JSON = stringPreferencesKey("taken_dates_json")
        private val KEY_LAST_SEEN_FAMILY_EVENT_MS = longPreferencesKey("last_seen_family_event_ms")
        private val KEY_ELDER_HELP_TOUR_SEEN = booleanPreferencesKey("elder_help_tour_seen")
    }
}
