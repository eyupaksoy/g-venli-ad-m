package com.example.receiver

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.GuvenliAdimApp
import com.example.MainActivity
import com.example.R
import com.example.alarm.MedicationAlarmScheduler
import com.example.data.local.LocalCareStore
import com.example.data.model.UserRole
import com.example.service.MobilityMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val localStore = LocalCareStore(appContext)
                val cachedMeds = localStore.getCachedMedications()
                if (cachedMeds.isNotEmpty()) {
                    MedicationAlarmScheduler(appContext).scheduleAll(cachedMeds)
                    Log.i(TAG, "Rescheduled ${cachedMeds.size} medication alarms after boot/update.")
                }

                val snapshot = localStore.getMonitoringSnapshot()
                if (snapshot.role == UserRole.ELDERLY && snapshot.monitoringEnabled) {
                    val startResult = runCatching {
                        val svcIntent = Intent(appContext, MobilityMonitorService::class.java).apply {
                            this.action = MobilityMonitorService.ACTION_START
                        }
                        ContextCompat.startForegroundService(appContext, svcIntent)
                    }
                    if (startResult.isFailure) {
                        Log.w(TAG, "OS restricted FGS start on boot; prompting user via notification", startResult.exceptionOrNull())
                        showResumeMonitoringNotification(appContext)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showResumeMonitoringNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            901,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, GuvenliAdimApp.CHANNEL_CHECKIN)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Cihaz Yeniden Başlatıldı")
            .setContentText("İlaç hatırlatmalarınız aktif. Hareketlilik takibini sürdürmek için uygulamayı açın.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(901, notification)
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
