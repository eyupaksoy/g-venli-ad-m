package com.example.ui.viewmodel

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.MedicationAlarmScheduler
import com.example.data.local.CachedMedicationAlarm
import com.example.data.local.LocalCareStore
import com.example.data.model.CareEventType
import com.example.data.model.CaregiverLink
import com.example.data.model.EventSeverity
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.MobilityEvent
import com.example.data.model.MobilityState
import com.example.data.model.MobilityStatus
import com.example.data.model.SensitivityLevel
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.CareRepository
import com.example.service.FamilyAlertListenerService
import com.example.service.LiveSensorTelemetry
import com.example.service.MobilityMonitorService
import com.example.util.NetworkMonitor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val appContext: Context,
    private val repository: CareRepository,
    private val localStore: LocalCareStore,
    private val alarmScheduler: MedicationAlarmScheduler,
    networkMonitor: NetworkMonitor,
    val currentUserId: String
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = networkMonitor.isCurrentlyOnline()
    )

    val liveTelemetry: StateFlow<LiveSensorTelemetry> = MobilityMonitorService.telemetry

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .toUiState("Profil yüklenemedi")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private data class TargetScope(
        val elderId: String,
        val isFamilyViewer: Boolean
    )

    private val targetScopeFlow: Flow<TargetScope?> = profileState
        .map { state ->
            val profile = (state as? UiState.Success)?.data ?: return@map null
            if (profile.roleEnum() == UserRole.ELDERLY) {
                TargetScope(elderId = profile.userId, isFamilyViewer = false)
            } else {
                val linked = profile.linkedElderId?.takeIf { it.isNotBlank() } ?: return@map null
                TargetScope(elderId = linked, isFamilyViewer = true)
            }
        }
        .distinctUntilChanged()

    val linkedElderProfileState: StateFlow<UiState<UserProfile?>> = targetScopeFlow
        .flatMapLatest { scope ->
            if (scope == null || !scope.isFamilyViewer) {
                flowOf<UiState<UserProfile?>>(UiState.Success(null))
            } else {
                repository.observeUserProfile(scope.elderId).toUiState("Yakın profili yüklenemedi")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(null)
        )

    val mobilityStatusState: StateFlow<UiState<MobilityStatus?>> = targetScopeFlow
        .flatMapLatest { scope ->
            if (scope == null) {
                flowOf<UiState<MobilityStatus?>>(UiState.Success(null))
            } else {
                repository.observeMobilityStatus(scope.elderId).toUiState("Hareketlilik durumu okunamadı")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val medicationsState: StateFlow<UiState<List<Medication>>> = targetScopeFlow
        .flatMapLatest { scope ->
            if (scope == null) {
                flowOf<UiState<List<Medication>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMedications(scope.elderId, scope.isFamilyViewer)
                    .toUiState("İlaç listesi yüklenemedi")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val medicationLogsState: StateFlow<UiState<List<MedicationLog>>> = targetScopeFlow
        .flatMapLatest { scope ->
            if (scope == null) {
                flowOf<UiState<List<MedicationLog>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMedicationLogs(scope.elderId, scope.isFamilyViewer)
                    .toUiState("İlaç geçmişi yüklenemedi")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val eventsState: StateFlow<UiState<List<MobilityEvent>>> = targetScopeFlow
        .flatMapLatest { scope ->
            if (scope == null) {
                flowOf<UiState<List<MobilityEvent>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMobilityEvents(scope.elderId, scope.isFamilyViewer)
                    .toUiState("Bildirim geçmişi yüklenemedi")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val caregiversState: StateFlow<UiState<List<CaregiverLink>>> = profileState
        .map { (it as? UiState.Success)?.data }
        .distinctUntilChanged()
        .flatMapLatest { profile ->
            if (profile == null || profile.roleEnum() != UserRole.ELDERLY) {
                flowOf<UiState<List<CaregiverLink>>>(UiState.Success(emptyList()))
            } else {
                repository.observeCaregivers(profile.userId).toUiState("Aile bağlantıları okunamadı")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    init {
        observeAndSyncLocalState()
    }

    private fun observeAndSyncLocalState() {
        // Sync user session preferences to LocalCareStore
        viewModelScope.launch {
            profileState.collect { state ->
                val profile = (state as? UiState.Success)?.data ?: return@collect
                localStore.updateUserSession(
                    elderId = if (profile.roleEnum() == UserRole.ELDERLY) profile.userId else "",
                    elderName = profile.displayName,
                    role = profile.roleEnum(),
                    linkedElderId = profile.linkedElderId,
                    caregiverUids = profile.caregiverUids,
                    thresholdMinutes = profile.inactivityThresholdMinutes,
                    responseTimeoutSeconds = profile.responseTimeoutSeconds,
                    sensitivityLevel = profile.sensitivityEnum(),
                    monitoringEnabled = profile.monitoringEnabled
                )

                // Start or stop FamilyAlertListenerService automatically when FAMILY user is paired
                if (profile.roleEnum() == UserRole.FAMILY && !profile.linkedElderId.isNullOrBlank()) {
                    startFamilyListenerService()
                } else {
                    stopFamilyListenerService()
                }
            }
        }

        // Sync caregiver list changes to elder profile and subcollection authorizedUids
        viewModelScope.launch {
            caregiversState.collect { state ->
                val caregivers = (state as? UiState.Success)?.data ?: return@collect
                val profile = (profileState.value as? UiState.Success)?.data ?: return@collect
                if (profile.roleEnum() != UserRole.ELDERLY) return@collect

                val uids = caregivers.map { it.familyUid }.distinct().take(10)
                if (uids != profile.caregiverUids) {
                    repository.syncAuthorizedUidsForElder(profile.userId, uids)
                }
            }
        }

        // Sync elder's medications to local cache and AlarmManager
        viewModelScope.launch {
            medicationsState.collect { state ->
                val meds = (state as? UiState.Success)?.data ?: return@collect
                val profile = (profileState.value as? UiState.Success)?.data ?: return@collect
                if (profile.roleEnum() != UserRole.ELDERLY) return@collect

                val cached = meds.map { med ->
                    CachedMedicationAlarm(
                        id = med.id,
                        elderId = med.elderId,
                        name = med.name,
                        dosage = med.dosage,
                        hour = med.hour.toInt(),
                        minute = med.minute.toInt(),
                        dailyRepeat = med.dailyRepeat,
                        active = med.active,
                        notes = med.notes,
                        authorizedUids = med.authorizedUids
                    )
                }
                localStore.saveCachedMedications(cached)
                alarmScheduler.scheduleAll(cached)
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun createRoleProfile(
        displayName: String,
        email: String,
        role: UserRole,
        relationLabel: String?
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createInitialProfile(displayName, email, role, relationLabel)
            _isBusy.value = false
            result.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Profil oluşturulamadı."
            }
        }
    }

    fun startMonitoring() {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.roleEnum() != UserRole.ELDERLY) return

        viewModelScope.launch {
            _isBusy.value = true
            localStore.setMonitoringEnabled(true)
            val svcIntent = Intent(appContext, MobilityMonitorService::class.java).apply {
                action = MobilityMonitorService.ACTION_START
            }
            val started = runCatching {
                ContextCompat.startForegroundService(appContext, svcIntent)
            }
            if (started.isSuccess) {
                repository.updateUserSettings(
                    displayName = profile.displayName,
                    inactivityThresholdMinutes = profile.inactivityThresholdMinutes,
                    responseTimeoutSeconds = profile.responseTimeoutSeconds,
                    sensitivityLevel = profile.sensitivityEnum(),
                    highContrastMode = profile.highContrastMode,
                    largeTextMode = profile.largeTextMode,
                    darkThemeMode = profile.darkThemeMode,
                    monitoringEnabled = true
                )
                repository.createMobilityEvent(
                    elderId = profile.userId,
                    elderName = profile.displayName,
                    eventType = CareEventType.MONITORING_STARTED,
                    severity = EventSeverity.INFO,
                    title = "Hareketlilik Takibi Başlatıldı",
                    message = "${profile.displayName} için evde hareketlilik takibi başlatıldı.",
                    caregiverUids = profile.caregiverUids
                )
                _actionMessage.value = "Hareketlilik takibi başlatıldı."
            } else {
                localStore.setMonitoringEnabled(false)
                _actionMessage.value = "Takip başlatılamadı: ${started.exceptionOrNull()?.localizedMessage ?: "İzin gerekli"}"
            }
            _isBusy.value = false
        }
    }

    fun stopMonitoring() {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.roleEnum() != UserRole.ELDERLY) return

        viewModelScope.launch {
            _isBusy.value = true
            localStore.setMonitoringEnabled(false)
            val svcIntent = Intent(appContext, MobilityMonitorService::class.java).apply {
                action = MobilityMonitorService.ACTION_STOP
            }
            runCatching { appContext.startService(svcIntent) }
            repository.updateUserSettings(
                displayName = profile.displayName,
                inactivityThresholdMinutes = profile.inactivityThresholdMinutes,
                responseTimeoutSeconds = profile.responseTimeoutSeconds,
                sensitivityLevel = profile.sensitivityEnum(),
                highContrastMode = profile.highContrastMode,
                largeTextMode = profile.largeTextMode,
                darkThemeMode = profile.darkThemeMode,
                monitoringEnabled = false
            )
            repository.createMobilityEvent(
                elderId = profile.userId,
                elderName = profile.displayName,
                eventType = CareEventType.MONITORING_STOPPED,
                severity = EventSeverity.INFO,
                title = "Hareketlilik Takibi Durduruldu",
                message = "${profile.displayName} hareketlilik takibini durdurdu.",
                caregiverUids = profile.caregiverUids
            )
            _actionMessage.value = "Hareketlilik takibi durduruldu."
            _isBusy.value = false
        }
    }

    fun confirmUserIsOkay() {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.roleEnum() != UserRole.ELDERLY) return

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(MobilityMonitorService.CHECKIN_NOTIFICATION_ID)

            localStore.resolveCheckInOkay(now)
            if (profile.monitoringEnabled || liveTelemetry.value.serviceRunning) {
                val svcIntent = Intent(appContext, MobilityMonitorService::class.java).apply {
                    action = MobilityMonitorService.ACTION_USER_CONFIRMED_OK
                }
                runCatching { appContext.startService(svcIntent) }
            }

            repository.updateMobilityStatus(
                elderId = profile.userId,
                monitoringActive = profile.monitoringEnabled || liveTelemetry.value.serviceRunning,
                state = if (profile.monitoringEnabled || liveTelemetry.value.serviceRunning) MobilityState.ACTIVE else MobilityState.PAUSED,
                lastMotionEpochMs = now,
                lastMagnitudeDelta = 0.0,
                caregiverUids = profile.caregiverUids
            )
            repository.createMobilityEvent(
                elderId = profile.userId,
                elderName = profile.displayName,
                eventType = CareEventType.RESPONDED_OK,
                severity = EventSeverity.INFO,
                title = "İyiyim Onayı Verildi",
                message = "${profile.displayName} iyi olduğunu bildirdi.",
                caregiverUids = profile.caregiverUids,
                eventEpochMs = now
            )
            _actionMessage.value = "Harika! İyi olduğunuz kaydedildi."
        }
    }

    fun addMedication(
        name: String,
        dosage: String,
        hour: Int,
        minute: Int,
        dailyRepeat: Boolean,
        notes: String
    ) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.roleEnum() != UserRole.ELDERLY) return

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addMedication(
                elderId = profile.userId,
                name = name,
                dosage = dosage,
                hour = hour,
                minute = minute,
                dailyRepeat = dailyRepeat,
                notes = notes,
                caregiverUids = profile.caregiverUids
            )
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "${it.name} hatırlatması eklendi (${it.formattedTime()})."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "İlaç eklenemedi."
            }
        }
    }

    fun toggleMedicationActive(med: Medication, active: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleMedicationActive(med.elderId, med.id, active)
            result.onSuccess {
                if (!active) alarmScheduler.cancelMedication(med.id)
                _actionMessage.value = if (active) "${med.name} hatırlatması açıldı." else "${med.name} hatırlatması kapatıldı."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Güncellenemedi."
            }
        }
    }

    fun deleteMedication(med: Medication) {
        viewModelScope.launch {
            alarmScheduler.cancelMedication(med.id)
            val result = repository.deleteMedication(med.elderId, med.id)
            result.onSuccess {
                _actionMessage.value = "${med.name} silindi."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "İlaç silinemedi."
            }
        }
    }

    fun markMedicationTaken(med: Medication) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.roleEnum() != UserRole.ELDERLY) return

        viewModelScope.launch {
            val todayKey = CareRepository.todayDateKey()
            localStore.markTakenDateForMedication(med.id, todayKey)
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(med.id.hashCode() and 0x7FFFFFFF)

            val result = repository.recordMedicationIntake(
                elderId = profile.userId,
                elderName = profile.displayName,
                medicationId = med.id,
                medicationName = med.name,
                scheduledHour = med.hour.toInt(),
                scheduledMinute = med.minute.toInt(),
                status = MedicationLogStatus.TAKEN,
                caregiverUids = profile.caregiverUids,
                dateKey = todayKey
            )
            result.onSuccess {
                _actionMessage.value = "${med.name} alındı olarak kaydedildi."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Kayıt sırasında hata oluştu."
            }
        }
    }

    fun regeneratePairingCode() {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.roleEnum() != UserRole.ELDERLY) return

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.regeneratePairingCode(profile.displayName, profile.pairingCode)
            _isBusy.value = false
            result.onSuccess { code ->
                _actionMessage.value = "Yeni eşleşme kodunuz: $code"
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Kod yenilenemedi."
            }
        }
    }

    fun pairWithElderCode(code: String, relationLabel: String) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.roleEnum() != UserRole.FAMILY) return

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.pairFamilyWithCode(
                familyName = profile.displayName,
                familyEmail = profile.email,
                relationLabel = relationLabel,
                rawCode = code
            )
            _isBusy.value = false
            result.onSuccess { doc ->
                _actionMessage.value = "${doc.elderName} ile güvenli eşleşme sağlandı!"
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Eşleşme başarısız oldu."
            }
        }
    }

    fun removeCaregiver(link: CaregiverLink, isSelfUnpair: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.removeCaregiverLink(link.elderId, link.familyUid, isSelfUnpair)
            _isBusy.value = false
            result.onSuccess {
                if (isSelfUnpair) stopFamilyListenerService()
                _actionMessage.value = "Aile bağlantısı kaldırıldı."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Bağlantı kaldırılamadı."
            }
        }
    }

    fun unpairSelfFromElder(elderId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.removeCaregiverLink(elderId, currentUserId, isSelfUnpair = true)
            _isBusy.value = false
            result.onSuccess {
                stopFamilyListenerService()
                _actionMessage.value = "Eşleşme sonlandırıldı."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Eşleşme sonlandırılamadı."
            }
        }
    }

    fun acknowledgeEvent(event: MobilityEvent) {
        if (event.acknowledgedByFamily) return
        viewModelScope.launch {
            val result = repository.acknowledgeMobilityEvent(event.elderId, event.id)
            result.onSuccess {
                _actionMessage.value = "Bildirim görüldü olarak işaretlendi."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "İşaretlenemedi."
            }
        }
    }

    fun updateSettings(
        displayName: String,
        inactivityThresholdMinutes: Long,
        responseTimeoutSeconds: Long,
        sensitivityLevel: SensitivityLevel,
        highContrastMode: Boolean,
        largeTextMode: Boolean,
        darkThemeMode: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateUserSettings(
                displayName = displayName,
                inactivityThresholdMinutes = inactivityThresholdMinutes,
                responseTimeoutSeconds = responseTimeoutSeconds,
                sensitivityLevel = sensitivityLevel,
                highContrastMode = highContrastMode,
                largeTextMode = largeTextMode,
                darkThemeMode = darkThemeMode
            )
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Ayarlar kaydedildi."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Ayarlar kaydedilemedi."
            }
        }
    }

    suspend fun prepareSignOutCleanup() {
        runCatching {
            appContext.startService(
                Intent(appContext, MobilityMonitorService::class.java).apply {
                    action = MobilityMonitorService.ACTION_STOP
                }
            )
        }
        stopFamilyListenerService()
        val cached = localStore.getCachedMedications()
        cached.forEach { alarmScheduler.cancelMedication(it.id) }
        localStore.clearSession()
    }

    private fun startFamilyListenerService() {
        val intent = Intent(appContext, FamilyAlertListenerService::class.java).apply {
            action = FamilyAlertListenerService.ACTION_START
        }
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }
    }

    private fun stopFamilyListenerService() {
        val intent = Intent(appContext, FamilyAlertListenerService::class.java).apply {
            action = FamilyAlertListenerService.ACTION_STOP
        }
        runCatching {
            appContext.startService(intent)
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }

    companion object {
        private const val TAG = "MainViewModel"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
