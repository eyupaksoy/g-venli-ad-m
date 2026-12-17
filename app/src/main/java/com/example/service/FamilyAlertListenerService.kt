package com.example.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.GuvenliAdimApp
import com.example.MainActivity
import com.example.R
import com.example.data.local.LocalCareStore
import com.example.data.model.CareEventType
import com.example.data.model.EventSeverity
import com.example.data.model.MobilityEvent
import com.example.data.repository.CareRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class FamilyAlertListenerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var localStore: LocalCareStore
    private lateinit var repository: CareRepository
    private var listenerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        localStore = LocalCareStore(applicationContext)
        repository = CareRepository(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCleanly()
            return START_NOT_STICKY
        }

        startForegroundSafe()
        startObservingElderAlerts()
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val notification = buildOngoingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                FAMILY_SERVICE_NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
            )
        } else {
            startForeground(FAMILY_SERVICE_NOTIFICATION_ID, notification)
        }
    }

    private fun startObservingElderAlerts() {
        if (listenerJob?.isActive == true) return
        listenerJob = serviceScope.launch {
            val snapshot = localStore.getMonitoringSnapshot()
            val elderId = snapshot.linkedElderId
            val currentUid = FirebaseAuth.getInstance().currentUser?.uid
            if (elderId.isBlank() || currentUid.isNullOrBlank()) {
                stopCleanly()
                return@launch
            }

            repository.observeMobilityEvents(elderId = elderId, isFamilyViewer = true)
                .catch { /* Handled in CareRepository logFirestoreErrors */ }
                .collect { events ->
                    val lastSeen = localStore.getLastSeenFamilyEventMs()
                    if (lastSeen == 0L) {
                        val newestMs = events.maxOfOrNull { it.eventEpochMs } ?: System.currentTimeMillis()
                        localStore.setLastSeenFamilyEventMs(newestMs)
                        return@collect
                    }

                    val freshAlerts = events.filter {
                        it.eventEpochMs > lastSeen &&
                            (it.eventTypeEnum() == CareEventType.FAMILY_ALERT_INACTIVITY ||
                                it.eventTypeEnum() == CareEventType.MEDICATION_MISSED ||
                                it.severityEnum() == EventSeverity.ALERT)
                    }

                    freshAlerts.forEach { alertEvent ->
                        postFamilyAlertNotification(alertEvent)
                    }

                    val newest = events.maxOfOrNull { it.eventEpochMs }
                    if (newest != null && newest > lastSeen) {
                        localStore.setLastSeenFamilyEventMs(newest)
                    }
                }
        }
    }

    private fun postFamilyAlertNotification(event: MobilityEvent) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            event.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, GuvenliAdimApp.CHANNEL_FAMILY_ALERT)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("${event.elderName}: ${event.title}")
            .setContentText(event.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(event.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(event.id.hashCode() and 0x7FFFFFFF, notification)
    }

    private fun buildOngoingNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            FAMILY_SERVICE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, GuvenliAdimApp.CHANNEL_MONITORING)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Aile Takip Bildirimleri Aktif")
            .setContentText("Yakınınızdan gelen hareketsizlik ve ilaç uyarıları dinleniyor.")
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun stopCleanly() {
        listenerJob?.cancel()
        listenerJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        listenerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val FAMILY_SERVICE_NOTIFICATION_ID = 2001
        const val ACTION_START = "com.example.action.START_FAMILY_LISTENER"
        const val ACTION_STOP = "com.example.action.STOP_FAMILY_LISTENER"
    }
}
