package com.example.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.GuvenliAdimApp
import com.example.MainActivity
import com.example.R
import com.example.data.local.LocalCareStore
import com.example.data.model.CareEventType
import com.example.data.model.EventSeverity
import com.example.data.model.MobilityState
import com.example.data.model.SensitivityLevel
import com.example.data.repository.CareRepository
import com.example.receiver.MobilityCheckInReceiver
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class LiveSensorTelemetry(
    val serviceRunning: Boolean = false,
    val sensorAvailable: Boolean = true,
    val currentMagnitudeDelta: Float = 0f,
    val lastMotionEpochMs: Long = System.currentTimeMillis(),
    val state: MobilityState = MobilityState.PAUSED,
    val pendingCheckInExpiresAtMs: Long = 0L
)

class MobilityMonitorService : Service(), SensorEventListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private lateinit var localStore: LocalCareStore
    private lateinit var repository: CareRepository
    private val motionAnalyzer = MotionAnalyzer()

    private var monitorLoopJob: Job? = null
    private var lastFirestoreSyncMs = 0L
    private var lastLocalStoreMotionWriteMs = 0L
    private var currentSensitivity = SensitivityLevel.MEDIUM
    private var lastMotionMs = System.currentTimeMillis()
    private var currentState = MobilityState.ACTIVE
    private var pendingCheckInId = ""
    private var pendingCheckInExpiresAtMs = 0L

    override fun onCreate() {
        super.onCreate()
        localStore = LocalCareStore(applicationContext)
        repository = CareRepository(applicationContext)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoringCleanly()
                return START_NOT_STICKY
            }
            ACTION_USER_CONFIRMED_OK -> {
                handleUserConfirmedOk()
                return START_STICKY
            }
            else -> {
                startForegroundSafe()
                startMonitoring()
                return START_STICKY
            }
        }
    }

    private fun startForegroundSafe() {
        val notification = buildOngoingNotification(
            "Hareketlilik takibi aktif",
            "Ev içi hareketleriniz güvenli şekilde izleniyor."
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                MONITORING_NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
                } else {
                    0
                }
            )
        } else {
            startForeground(MONITORING_NOTIFICATION_ID, notification)
        }
    }

    private fun startMonitoring() {
        motionAnalyzer.reset()
        val sensor = accelerometer
        val sensorReady = if (sensor != null) {
            sensorManager.unregisterListener(this)
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        } else {
            Log.w(TAG, "Accelerometer sensor unavailable on this device")
            false
        }

        if (monitorLoopJob?.isActive == true) return

        serviceScope.launch {
            val snapshot = localStore.getMonitoringSnapshot()
            lastMotionMs = if (snapshot.lastMotionEpochMs > 0L) snapshot.lastMotionEpochMs else System.currentTimeMillis()
            currentSensitivity = snapshot.sensitivityLevel
            currentState = if (snapshot.mobilityState == MobilityState.PAUSED) MobilityState.ACTIVE else snapshot.mobilityState
            pendingCheckInId = snapshot.pendingCheckInId
            pendingCheckInExpiresAtMs = snapshot.pendingCheckInExpiresAtMs

            localStore.setMonitoringEnabled(true)
            emitTelemetry(sensorAvailable = sensorReady, delta = 0f)
            syncStatusToFirestore(force = true, delta = 0.0)
        }

        monitorLoopJob = serviceScope.launch {
            while (isActive) {
                delay(TICK_INTERVAL_MS)
                evaluateInactivityTick()
            }
        }
    }

    private suspend fun evaluateInactivityTick() {
        val snapshot = localStore.getMonitoringSnapshot()
        if (!snapshot.monitoringEnabled) {
            stopMonitoringCleanly()
            return
        }
        currentSensitivity = snapshot.sensitivityLevel

        val now = System.currentTimeMillis()
        val thresholdMs = snapshot.thresholdMinutes.coerceIn(1L, 720L) * 60_000L
        val timeoutMs = snapshot.responseTimeoutSeconds.coerceIn(15L, 600L) * 1000L
        val idleMs = now - lastMotionMs

        when (currentState) {
            MobilityState.ACTIVE, MobilityState.IDLE_WARNING, MobilityState.PAUSED -> {
                if (idleMs >= thresholdMs) {
                    // Trigger check-in notification to elderly user
                    val checkInId = UUID.randomUUID().toString()
                    val expiresAt = now + timeoutMs
                    currentState = MobilityState.CHECK_IN_SENT
                    pendingCheckInId = checkInId
                    pendingCheckInExpiresAtMs = expiresAt
                    localStore.setPendingCheckIn(checkInId, expiresAt)

                    postCheckInNotification(
                        title = "İyi Misiniz?",
                        message = "${snapshot.thresholdMinutes} dakikadır hareket algılanmadı. İyiyseniz 'İyiyim' butonuna dokunun."
                    )

                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    if (!uid.isNullOrBlank() && uid == snapshot.elderId) {
                        repository.createMobilityEvent(
                            elderId = uid,
                            elderName = snapshot.elderName,
                            eventType = CareEventType.CHECK_IN_SENT,
                            severity = EventSeverity.WARNING,
                            title = "Hareketlilik Kontrolü Gönderildi",
                            message = "${snapshot.thresholdMinutes} dakika hareketsizlik sonrası kontrol bildirimi gönderildi.",
                            caregiverUids = snapshot.caregiverUids,
                            eventEpochMs = now
                        )
                        syncStatusToFirestore(force = true, delta = 0.0)
                    }
                    emitTelemetry(sensorAvailable = accelerometer != null, delta = 0f)
                } else if (idleMs >= (thresholdMs * 0.7).toLong() && currentState != MobilityState.IDLE_WARNING) {
                    currentState = MobilityState.IDLE_WARNING
                    emitTelemetry(sensorAvailable = accelerometer != null, delta = 0f)
                    syncStatusToFirestore(force = true, delta = 0.0)
                }
            }

            MobilityState.CHECK_IN_SENT -> {
                if (pendingCheckInExpiresAtMs > 0L && now >= pendingCheckInExpiresAtMs) {
                    // Timeout expired without user response -> notify family
                    currentState = MobilityState.ALERT_TRIGGERED
                    localStore.markAlertTriggered(now)

                    postCheckInNotification(
                        title = "Ailenize Bildirim Gönderildi",
                        message = "Kontrol bildirimine ${snapshot.responseTimeoutSeconds} saniye içinde yanıt verilmedi. İyiyseniz yine 'İyiyim'e dokunabilirsiniz."
                    )

                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    if (!uid.isNullOrBlank() && uid == snapshot.elderId) {
                        repository.createMobilityEvent(
                            elderId = uid,
                            elderName = snapshot.elderName,
                            eventType = CareEventType.FAMILY_ALERT_INACTIVITY,
                            severity = EventSeverity.ALERT,
                            title = "Uzun Süreli Hareketsizlik Uyarısı",
                            message = "${snapshot.elderName} için ${snapshot.thresholdMinutes} dakika hareketsizlik sonrası kontrol bildirimi yanıtsız kaldı.",
                            caregiverUids = snapshot.caregiverUids,
                            eventEpochMs = now
                        )
                        syncStatusToFirestore(force = true, delta = 0.0)
                    }
                    emitTelemetry(sensorAvailable = accelerometer != null, delta = 0f)
                }
            }

            MobilityState.ALERT_TRIGGERED -> {
                // Keep service running; user can still tap 'İyiyim' or move significantly
            }
        }

        if (now - lastFirestoreSyncMs >= FIRESTORE_HEARTBEAT_MS) {
            syncStatusToFirestore(force = false, delta = _telemetry.value.currentMagnitudeDelta.toDouble())
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val now = System.currentTimeMillis()
        val result = motionAnalyzer.processSample(
            x = event.values[0],
            y = event.values[1],
            z = event.values[2],
            sensitivity = currentSensitivity,
            timestampMs = now
        )

        if (result.meaningfulMotionDetected) {
            lastMotionMs = now
            // If user wasn't in pending check-in / alert, restore ACTIVE state;
            // during CHECK_IN_SENT we require explicit "İyiyim" confirmation or strong sustained motion?
            // Spec says: "Bildirimde 'İyiyim' şeklinde bir cevap butonu bulunmalı. Kullanıcı cevap verirse olay normal şekilde kapatılmalı."
            if (currentState == MobilityState.IDLE_WARNING || currentState == MobilityState.PAUSED) {
                currentState = MobilityState.ACTIVE
            }

            if (now - lastLocalStoreMotionWriteMs >= 4_000L) {
                lastLocalStoreMotionWriteMs = now
                serviceScope.launch {
                    localStore.recordMotionDetected(now)
                }
            }
        }

        emitTelemetry(sensorAvailable = true, delta = result.linearMagnitude)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }

    private fun handleUserConfirmedOk() {
        val now = System.currentTimeMillis()
        lastMotionMs = now
        currentState = MobilityState.ACTIVE
        pendingCheckInId = ""
        pendingCheckInExpiresAtMs = 0L

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(CHECKIN_NOTIFICATION_ID)

        emitTelemetry(sensorAvailable = accelerometer != null, delta = 0f)
        serviceScope.launch {
            localStore.resolveCheckInOkay(now)
            syncStatusToFirestore(force = true, delta = 0.0)
        }
    }

    private fun stopMonitoringCleanly() {
        monitorLoopJob?.cancel()
        monitorLoopJob = null
        sensorManager.unregisterListener(this)
        currentState = MobilityState.PAUSED
        pendingCheckInId = ""
        pendingCheckInExpiresAtMs = 0L

        serviceScope.launch {
            localStore.setMonitoringEnabled(false)
            syncStatusToFirestore(force = true, delta = 0.0, activeOverride = false)
            _telemetry.value = LiveSensorTelemetry(
                serviceRunning = false,
                sensorAvailable = accelerometer != null,
                currentMagnitudeDelta = 0f,
                lastMotionEpochMs = lastMotionMs,
                state = MobilityState.PAUSED
            )
            ServiceCompat.stopForeground(this@MobilityMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun syncStatusToFirestore(
        force: Boolean,
        delta: Double,
        activeOverride: Boolean? = null
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastFirestoreSyncMs < FIRESTORE_HEARTBEAT_MS) return
        lastFirestoreSyncMs = now

        val snapshot = localStore.getMonitoringSnapshot()
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (uid != snapshot.elderId) return

        repository.updateMobilityStatus(
            elderId = uid,
            monitoringActive = activeOverride ?: snapshot.monitoringEnabled,
            state = currentState,
            lastMotionEpochMs = lastMotionMs,
            lastMagnitudeDelta = delta,
            caregiverUids = snapshot.caregiverUids,
            pendingCheckInId = pendingCheckInId.ifBlank { null },
            pendingCheckInExpiresAtMs = pendingCheckInExpiresAtMs.takeIf { it > 0L }
        )
    }

    private fun emitTelemetry(sensorAvailable: Boolean, delta: Float) {
        _telemetry.value = LiveSensorTelemetry(
            serviceRunning = true,
            sensorAvailable = sensorAvailable,
            currentMagnitudeDelta = delta,
            lastMotionEpochMs = lastMotionMs,
            state = currentState,
            pendingCheckInExpiresAtMs = pendingCheckInExpiresAtMs
        )
    }

    private fun buildOngoingNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            MONITORING_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, GuvenliAdimApp.CHANNEL_MONITORING)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun postCheckInNotification(title: String, message: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            CHECKIN_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val okIntent = Intent(this, MobilityCheckInReceiver::class.java).apply {
            action = MobilityCheckInReceiver.ACTION_RESPOND_OK
        }
        val okPi = PendingIntent.getBroadcast(
            this,
            CHECKIN_NOTIFICATION_ID + 1,
            okIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, GuvenliAdimApp.CHANNEL_CHECKIN)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setContentIntent(contentPi)
            .addAction(
                android.R.drawable.ic_menu_myplaces,
                getString(R.string.action_im_okay),
                okPi
            )
            .build()

        nm.notify(CHECKIN_NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        monitorLoopJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "MobilityMonitorService"
        private const val TICK_INTERVAL_MS = 3_000L
        private const val FIRESTORE_HEARTBEAT_MS = 25_000L

        const val MONITORING_NOTIFICATION_ID = 1001
        const val CHECKIN_NOTIFICATION_ID = 1002

        const val ACTION_START = "com.example.action.START_MOBILITY_MONITOR"
        const val ACTION_STOP = "com.example.action.STOP_MOBILITY_MONITOR"
        const val ACTION_USER_CONFIRMED_OK = "com.example.action.USER_CONFIRMED_OK"

        private val _telemetry = MutableStateFlow(LiveSensorTelemetry())
        val telemetry: StateFlow<LiveSensorTelemetry> = _telemetry.asStateFlow()
    }
}
