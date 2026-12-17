package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.CareEventType
import com.example.data.model.CaregiverLink
import com.example.data.model.EventSeverity
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.MobilityEvent
import com.example.data.model.MobilityState
import com.example.data.model.MobilityStatus
import com.example.data.model.PairingCodeDoc
import com.example.data.model.SensitivityLevel
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CareRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = FirebaseAuth.getInstance()
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Kullanıcı oturumu açık değil." }
        return uid
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        activeUid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == activeUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- Profile & Role Management ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        require(userId.isNotBlank()) { "User ID boş olamaz." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun getUserProfileOnce(userId: String): Result<UserProfile?> {
        val path = "users/$userId"
        return try {
            requireUserId()
            val snap = db.collection("users").document(userId).get().await()
            val profile = if (snap.exists()) {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createInitialProfile(
        displayName: String,
        email: String,
        role: UserRole,
        relationLabel: String? = null
    ): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        val path = "users/$uid"
        return try {
            val cleanName = displayName.trim().ifBlank { "Kullanıcı" }.take(60)
            val cleanEmail = email.trim().take(120)
            val code = if (role == UserRole.ELDERLY) generatePairingCodeString() else null

            val profile = UserProfile(
                id = uid,
                userId = uid,
                displayName = cleanName,
                email = cleanEmail,
                role = role.name,
                pairingCode = code,
                relationLabel = relationLabel?.trim()?.take(40)?.ifBlank { null },
                caregiverUids = emptyList(),
                inactivityThresholdMinutes = 30L,
                responseTimeoutSeconds = 60L,
                sensitivityLevel = SensitivityLevel.MEDIUM.name,
                monitoringEnabled = false,
                highContrastMode = false,
                largeTextMode = true,
                darkThemeMode = false
            )

            db.collection("users").document(uid).set(profile.toCreateMap()).await()

            if (role == UserRole.ELDERLY && code != null) {
                val codePayload = mapOf(
                    "code" to code,
                    "elderId" to uid,
                    "elderName" to cleanName,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("pairing_codes").document(code).set(codePayload).await()

                val statusPayload = mapOf(
                    "elderId" to uid,
                    "monitoringActive" to false,
                    "state" to MobilityState.PAUSED.name,
                    "lastMotionEpochMs" to System.currentTimeMillis(),
                    "lastMagnitudeDelta" to 0.0,
                    "authorizedUids" to listOf(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("users").document(uid).collection("status").document("mobility")
                    .set(statusPayload).await()
            }

            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserSettings(
        displayName: String,
        inactivityThresholdMinutes: Long,
        responseTimeoutSeconds: Long,
        sensitivityLevel: SensitivityLevel,
        highContrastMode: Boolean,
        largeTextMode: Boolean,
        darkThemeMode: Boolean,
        monitoringEnabled: Boolean? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        val path = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "displayName" to displayName.trim().ifBlank { "Kullanıcı" }.take(60),
                "inactivityThresholdMinutes" to inactivityThresholdMinutes.coerceIn(1L, 720L),
                "responseTimeoutSeconds" to responseTimeoutSeconds.coerceIn(15L, 600L),
                "sensitivityLevel" to sensitivityLevel.name,
                "highContrastMode" to highContrastMode,
                "largeTextMode" to largeTextMode,
                "darkThemeMode" to darkThemeMode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (monitoringEnabled != null) {
                updates["monitoringEnabled"] = monitoringEnabled
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Family Pairing & Caregiver Access Sync ---

    suspend fun regeneratePairingCode(elderName: String, oldCode: String?): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        val newCode = generatePairingCodeString()
        val path = "pairing_codes/$newCode"
        return try {
            if (!oldCode.isNullOrBlank()) {
                runCatching {
                    db.collection("pairing_codes").document(oldCode).delete().await()
                }
            }
            db.collection("pairing_codes").document(newCode).set(
                mapOf(
                    "code" to newCode,
                    "elderId" to uid,
                    "elderName" to elderName.trim().ifBlank { "Kullanıcı" }.take(60),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "pairingCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun pairFamilyWithCode(
        familyName: String,
        familyEmail: String,
        relationLabel: String,
        rawCode: String
    ): Result<PairingCodeDoc> {
        val familyUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        val code = rawCode.trim().uppercase(Locale.ROOT)
        if (!Regex("^[A-Z0-9]{6}$").matches(code)) {
            return Result.failure(IllegalArgumentException("Eşleşme kodu 6 haneli harf ve rakamlardan oluşmalıdır."))
        }
        val codePath = "pairing_codes/$code"
        return try {
            val codeSnap = db.collection("pairing_codes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("Bu eşleşme kodu bulunamadı. Lütfen kodu kontrol edin."))
            }
            val codeDoc = codeSnap.toObject(PairingCodeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Eşleşme kodu okunamadı."))

            if (!codeDoc.active) {
                return Result.failure(IllegalStateException("Bu eşleşme kodu artık aktif değil."))
            }
            if (codeDoc.elderId == familyUid) {
                return Result.failure(IllegalArgumentException("Kendi eşleşme kodunuzla kendinizi ekleyemezsiniz."))
            }

            val cleanName = familyName.trim().ifBlank { "Aile Üyesi" }.take(60)
            val cleanRelation = relationLabel.trim().ifBlank { "Aile Yakını" }.take(40)
            val caregiverRef = db.collection("users").document(codeDoc.elderId)
                .collection("caregivers").document(familyUid)

            caregiverRef.set(
                mapOf(
                    "elderId" to codeDoc.elderId,
                    "familyUid" to familyUid,
                    "familyName" to cleanName,
                    "familyEmail" to familyEmail.trim().take(120),
                    "relationLabel" to cleanRelation,
                    "pairingCode" to code,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("users").document(familyUid).update(
                mapOf(
                    "linkedElderId" to codeDoc.elderId,
                    "linkedElderName" to codeDoc.elderName,
                    "relationLabel" to cleanRelation,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(codeDoc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, codePath)
            Result.failure(e)
        }
    }

    fun observeCaregivers(elderId: String): Flow<List<CaregiverLink>> = flow {
        val uid = requireUserId()
        val path = "users/$elderId/caregivers"
        emitAll(
            db.collection("users").document(elderId).collection("caregivers")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CaregiverLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.active }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun removeCaregiverLink(elderId: String, familyUid: String, isSelfUnpair: Boolean): Result<Unit> {
        val path = "users/$elderId/caregivers/$familyUid"
        return try {
            requireUserId()
            db.collection("users").document(elderId).collection("caregivers").document(familyUid).delete().await()
            if (isSelfUnpair) {
                db.collection("users").document(familyUid).update(
                    mapOf(
                        "linkedElderId" to FieldValue.delete(),
                        "linkedElderName" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncAuthorizedUidsForElder(elderId: String, caregiverUids: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        if (uid != elderId) return Result.success(Unit)
        val normalizedCaregivers = caregiverUids.distinct().filter { it.isNotBlank() && it != elderId }.take(10)
        val authorizedUids = (listOf(elderId) + normalizedCaregivers).distinct().take(11)
        return try {
            db.collection("users").document(elderId).update(
                mapOf(
                    "caregiverUids" to normalizedCaregivers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val batch = db.batch()
            val meds = db.collection("users").document(elderId).collection("medications").get().await()
            meds.documents.forEach { doc ->
                batch.update(doc.reference, mapOf("authorizedUids" to authorizedUids, "updatedAt" to FieldValue.serverTimestamp()))
            }
            val logs = db.collection("users").document(elderId).collection("medication_logs").get().await()
            logs.documents.forEach { doc ->
                batch.update(doc.reference, mapOf("authorizedUids" to authorizedUids, "updatedAt" to FieldValue.serverTimestamp()))
            }
            val events = db.collection("users").document(elderId).collection("mobility_events").get().await()
            events.documents.forEach { doc ->
                batch.update(doc.reference, mapOf("authorizedUids" to authorizedUids, "updatedAt" to FieldValue.serverTimestamp()))
            }
            val statusRef = db.collection("users").document(elderId).collection("status").document("mobility")
            val statusSnap = statusRef.get().await()
            if (statusSnap.exists()) {
                batch.update(statusRef, mapOf("authorizedUids" to authorizedUids, "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$elderId")
            Result.failure(e)
        }
    }

    // --- Mobility Status & Events ---

    fun observeMobilityStatus(elderId: String): Flow<MobilityStatus?> = flow {
        val uid = requireUserId()
        val path = "users/$elderId/status/mobility"
        emitAll(
            db.collection("users").document(elderId).collection("status").document("mobility")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(MobilityStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun updateMobilityStatus(
        elderId: String,
        monitoringActive: Boolean,
        state: MobilityState,
        lastMotionEpochMs: Long,
        lastMagnitudeDelta: Double,
        caregiverUids: List<String>,
        pendingCheckInId: String? = null,
        pendingCheckInExpiresAtMs: Long? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        if (uid != elderId) return Result.failure(IllegalStateException("Yalnızca yaşlı kullanıcı kendi durumunu güncelleyebilir."))
        val path = "users/$elderId/status/mobility"
        val authorizedUids = (listOf(elderId) + caregiverUids).distinct().take(11)
        return try {
            val payload = mapOf(
                "elderId" to elderId,
                "monitoringActive" to monitoringActive,
                "state" to state.name,
                "lastMotionEpochMs" to lastMotionEpochMs.coerceAtLeast(0L),
                "lastMagnitudeDelta" to lastMagnitudeDelta,
                "pendingCheckInId" to pendingCheckInId?.takeIf { it.isNotBlank() },
                "pendingCheckInExpiresAtMs" to pendingCheckInExpiresAtMs?.coerceAtLeast(0L),
                "authorizedUids" to authorizedUids,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("users").document(elderId).collection("status").document("mobility")
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeMobilityEvents(elderId: String, isFamilyViewer: Boolean): Flow<List<MobilityEvent>> = flow {
        val uid = requireUserId()
        val path = "users/$elderId/mobility_events"
        val baseRef = db.collection("users").document(elderId).collection("mobility_events")
        val query = if (isFamilyViewer) {
            baseRef.whereArrayContains("authorizedUids", uid)
        } else {
            baseRef
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(MobilityEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.eventEpochMs }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createMobilityEvent(
        elderId: String,
        elderName: String,
        eventType: CareEventType,
        severity: EventSeverity,
        title: String,
        message: String,
        caregiverUids: List<String>,
        eventEpochMs: Long = System.currentTimeMillis()
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        if (uid != elderId) return Result.failure(IllegalStateException("Yetkisiz işlem"))
        val docRef = db.collection("users").document(elderId).collection("mobility_events").document()
        val authorizedUids = (listOf(elderId) + caregiverUids).distinct().take(11)
        return try {
            val payload = mapOf(
                "elderId" to elderId,
                "elderName" to elderName.trim().ifBlank { "Kullanıcı" }.take(60),
                "eventType" to eventType.name,
                "severity" to severity.name,
                "title" to title.trim().ifBlank { "Bildirim" }.take(100),
                "message" to message.trim().ifBlank { "Durum güncellemesi" }.take(300),
                "acknowledgedByFamily" to false,
                "eventEpochMs" to eventEpochMs.coerceAtLeast(0L),
                "authorizedUids" to authorizedUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeMobilityEvent(elderId: String, eventId: String): Result<Unit> {
        val path = "users/$elderId/mobility_events/$eventId"
        return try {
            requireUserId()
            db.collection("users").document(elderId).collection("mobility_events").document(eventId)
                .update(
                    mapOf(
                        "acknowledgedByFamily" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Medications & Logs ---

    fun observeMedications(elderId: String, isFamilyViewer: Boolean): Flow<List<Medication>> = flow {
        val uid = requireUserId()
        val path = "users/$elderId/medications"
        val baseRef = db.collection("users").document(elderId).collection("medications")
        val query = if (isFamilyViewer) {
            baseRef.whereArrayContains("authorizedUids", uid)
        } else {
            baseRef
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Medication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<Medication> { it.hour }.thenBy { it.minute })
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun addMedication(
        elderId: String,
        name: String,
        dosage: String,
        hour: Int,
        minute: Int,
        dailyRepeat: Boolean,
        notes: String,
        caregiverUids: List<String>
    ): Result<Medication> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        if (uid != elderId) return Result.failure(IllegalStateException("Yetkisiz işlem"))
        val cleanName = name.trim().take(80)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("İlaç adı boş olamaz."))
        val docRef = db.collection("users").document(elderId).collection("medications").document()
        val authorizedUids = (listOf(elderId) + caregiverUids).distinct().take(11)
        return try {
            val payload = mapOf(
                "elderId" to elderId,
                "name" to cleanName,
                "dosage" to dosage.trim().take(60),
                "hour" to hour.coerceIn(0, 23).toLong(),
                "minute" to minute.coerceIn(0, 59).toLong(),
                "dailyRepeat" to dailyRepeat,
                "active" to true,
                "notes" to notes.trim().take(200),
                "authorizedUids" to authorizedUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                Medication(
                    id = docRef.id,
                    elderId = elderId,
                    name = cleanName,
                    dosage = dosage.trim().take(60),
                    hour = hour.coerceIn(0, 23).toLong(),
                    minute = minute.coerceIn(0, 59).toLong(),
                    dailyRepeat = dailyRepeat,
                    active = true,
                    notes = notes.trim().take(200),
                    authorizedUids = authorizedUids
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleMedicationActive(elderId: String, medicationId: String, active: Boolean): Result<Unit> {
        val path = "users/$elderId/medications/$medicationId"
        return try {
            requireUserId()
            db.collection("users").document(elderId).collection("medications").document(medicationId)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMedication(elderId: String, medicationId: String): Result<Unit> {
        val path = "users/$elderId/medications/$medicationId"
        return try {
            requireUserId()
            db.collection("users").document(elderId).collection("medications").document(medicationId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMedicationLogs(elderId: String, isFamilyViewer: Boolean): Flow<List<MedicationLog>> = flow {
        val uid = requireUserId()
        val path = "users/$elderId/medication_logs"
        val baseRef = db.collection("users").document(elderId).collection("medication_logs")
        val query = if (isFamilyViewer) {
            baseRef.whereArrayContains("authorizedUids", uid)
        } else {
            baseRef
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(MedicationLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun recordMedicationIntake(
        elderId: String,
        elderName: String,
        medicationId: String,
        medicationName: String,
        scheduledHour: Int,
        scheduledMinute: Int,
        status: MedicationLogStatus,
        caregiverUids: List<String>,
        dateKey: String = todayDateKey()
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Oturum gerekli"))
        if (uid != elderId) return Result.failure(IllegalStateException("Yetkisiz işlem"))
        val logId = "${medicationId}_${dateKey}"
        val docRef = db.collection("users").document(elderId).collection("medication_logs").document(logId)
        val authorizedUids = (listOf(elderId) + caregiverUids).distinct().take(11)
        val nowMs = System.currentTimeMillis()
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mapOf(
                    "status" to status.name,
                    "takenAtEpochMs" to if (status == MedicationLogStatus.TAKEN) nowMs else null,
                    "authorizedUids" to authorizedUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "elderId" to elderId,
                    "medicationId" to medicationId,
                    "medicationName" to medicationName.take(80),
                    "scheduledHour" to scheduledHour.coerceIn(0, 23).toLong(),
                    "scheduledMinute" to scheduledMinute.coerceIn(0, 59).toLong(),
                    "scheduledDateKey" to dateKey,
                    "status" to status.name,
                    "takenAtEpochMs" to if (status == MedicationLogStatus.TAKEN) nowMs else null,
                    "authorizedUids" to authorizedUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }

            if (status == MedicationLogStatus.TAKEN) {
                createMobilityEvent(
                    elderId = elderId,
                    elderName = elderName,
                    eventType = CareEventType.MEDICATION_TAKEN,
                    severity = EventSeverity.INFO,
                    title = "İlaç Alındı",
                    message = "$medicationName ilacı saat %02d:%02d için alındı olarak işaretlendi.".format(scheduledHour, scheduledMinute),
                    caregiverUids = caregiverUids,
                    eventEpochMs = nowMs
                )
            } else if (status == MedicationLogStatus.MISSED) {
                createMobilityEvent(
                    elderId = elderId,
                    elderName = elderName,
                    eventType = CareEventType.MEDICATION_MISSED,
                    severity = EventSeverity.WARNING,
                    title = "Kaçırılan İlaç Hatırlatması",
                    message = "$medicationName ilacı (%02d:%02d) henüz alındı olarak işaretlenmedi.".format(scheduledHour, scheduledMinute),
                    caregiverUids = caregiverUids,
                    eventEpochMs = nowMs
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    companion object {
        private val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()
        private val random = SecureRandom()

        fun generatePairingCodeString(): String = buildString(6) {
            repeat(6) {
                append(CODE_CHARS[random.nextInt(CODE_CHARS.size)])
            }
        }

        fun todayDateKey(): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        }
    }
}
