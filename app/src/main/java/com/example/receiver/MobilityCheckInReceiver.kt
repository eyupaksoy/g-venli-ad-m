package com.example.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.LocalCareStore
import com.example.data.model.CareEventType
import com.example.data.model.EventSeverity
import com.example.data.model.MobilityState
import com.example.data.repository.CareRepository
import com.example.service.MobilityMonitorService
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MobilityCheckInReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RESPOND_OK) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(MobilityMonitorService.CHECKIN_NOTIFICATION_ID)

                val localStore = LocalCareStore(appContext)
                val snapshot = localStore.getMonitoringSnapshot()
                localStore.resolveCheckInOkay(System.currentTimeMillis())

                // Notify running service to reset its internal state
                if (snapshot.monitoringEnabled) {
                    val svcIntent = Intent(appContext, MobilityMonitorService::class.java).apply {
                        action = MobilityMonitorService.ACTION_USER_CONFIRMED_OK
                    }
                    runCatching { appContext.startService(svcIntent) }
                }

                val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                if (!currentUid.isNullOrBlank() && currentUid == snapshot.elderId) {
                    val repo = CareRepository(appContext)
                    repo.updateMobilityStatus(
                        elderId = currentUid,
                        monitoringActive = snapshot.monitoringEnabled,
                        state = if (snapshot.monitoringEnabled) MobilityState.ACTIVE else MobilityState.PAUSED,
                        lastMotionEpochMs = System.currentTimeMillis(),
                        lastMagnitudeDelta = 0.0,
                        caregiverUids = snapshot.caregiverUids
                    )
                    repo.createMobilityEvent(
                        elderId = currentUid,
                        elderName = snapshot.elderName,
                        eventType = CareEventType.RESPONDED_OK,
                        severity = EventSeverity.INFO,
                        title = "Kullanıcı 'İyiyim' Dedi",
                        message = "${snapshot.elderName} kontrol bildirimini yanıtladı ve iyi olduğunu onayladı.",
                        caregiverUids = snapshot.caregiverUids
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_RESPOND_OK = "com.example.action.RESPOND_OK"
    }
}
