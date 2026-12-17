package com.example.receiver

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.GuvenliAdimApp
import com.example.MainActivity
import com.example.R
import com.example.alarm.MedicationAlarmScheduler
import com.example.data.local.LocalCareStore
import com.example.data.model.MedicationLogStatus
import com.example.data.repository.CareRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MedicationAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val medId = intent.getStringExtra(EXTRA_MED_ID) ?: return
        val medName = intent.getStringExtra(EXTRA_MED_NAME) ?: "İlaç"
        val medDosage = intent.getStringExtra(EXTRA_MED_DOSAGE) ?: ""
        val hour = intent.getIntExtra(EXTRA_MED_HOUR, 9)
        val minute = intent.getIntExtra(EXTRA_MED_MINUTE, 0)
        val dailyRepeat = intent.getBooleanExtra(EXTRA_DAILY_REPEAT, true)

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val localStore = LocalCareStore(appContext)
                val todayKey = CareRepository.todayDateKey()
                val notifId = medId.hashCode() and 0x7FFFFFFF

                when (action) {
                    ACTION_MEDICATION_REMINDER -> {
                        val alreadyTakenDate = localStore.getTakenDateForMedication(medId)
                        if (alreadyTakenDate != todayKey) {
                            showMedicationNotification(
                                context = appContext,
                                notifId = notifId,
                                medId = medId,
                                medName = medName,
                                medDosage = medDosage,
                                hour = hour,
                                minute = minute
                            )
                        }
                        if (dailyRepeat) {
                            val cached = localStore.getCachedMedications().firstOrNull { it.id == medId }
                            if (cached != null && cached.active) {
                                MedicationAlarmScheduler(appContext).scheduleMedication(cached, forceNextDay = true)
                            }
                        }
                    }

                    ACTION_MARK_TAKEN -> {
                        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        nm?.cancel(notifId)
                        localStore.markTakenDateForMedication(medId, todayKey)

                        val snapshot = localStore.getMonitoringSnapshot()
                        val uid = FirebaseAuth.getInstance().currentUser?.uid
                        if (!uid.isNullOrBlank() && uid == snapshot.elderId) {
                            CareRepository(appContext).recordMedicationIntake(
                                elderId = uid,
                                elderName = snapshot.elderName,
                                medicationId = medId,
                                medicationName = medName,
                                scheduledHour = hour,
                                scheduledMinute = minute,
                                status = MedicationLogStatus.TAKEN,
                                caregiverUids = snapshot.caregiverUids,
                                dateKey = todayKey
                            )
                        }
                    }

                    ACTION_CHECK_MISSED -> {
                        val alreadyTakenDate = localStore.getTakenDateForMedication(medId)
                        if (alreadyTakenDate != todayKey) {
                            val snapshot = localStore.getMonitoringSnapshot()
                            val uid = FirebaseAuth.getInstance().currentUser?.uid
                            if (!uid.isNullOrBlank() && uid == snapshot.elderId) {
                                CareRepository(appContext).recordMedicationIntake(
                                    elderId = uid,
                                    elderName = snapshot.elderName,
                                    medicationId = medId,
                                    medicationName = medName,
                                    scheduledHour = hour,
                                    scheduledMinute = minute,
                                    status = MedicationLogStatus.MISSED,
                                    caregiverUids = snapshot.caregiverUids,
                                    dateKey = todayKey
                                )
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showMedicationNotification(
        context: Context,
        notifId: Int,
        medId: String,
        medName: String,
        medDosage: String,
        hour: Int,
        minute: Int
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takenIntent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            this.action = ACTION_MARK_TAKEN
            putExtra(EXTRA_MED_ID, medId)
            putExtra(EXTRA_MED_NAME, medName)
            putExtra(EXTRA_MED_HOUR, hour)
            putExtra(EXTRA_MED_MINUTE, minute)
        }
        val takenPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 5000,
            takenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dosageText = if (medDosage.isNotBlank()) " ($medDosage)" else ""
        val timeText = "%02d:%02d".format(hour, minute)

        val notification = NotificationCompat.Builder(context, GuvenliAdimApp.CHANNEL_MEDICATION)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("İlaç Zamanı: $medName")
            .setContentText("Saat $timeText için $medName$dosageText ilacınızı almayı unutmayın.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Saat $timeText için $medName$dosageText ilacınızı alma zamanınız geldi. Aldıktan sonra aşağıdaki 'İlacımı Aldım' butonuna dokunun.")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_send,
                context.getString(R.string.action_took_medicine),
                takenPendingIntent
            )
            .build()

        nm.notify(notifId, notification)
    }

    companion object {
        const val ACTION_MEDICATION_REMINDER = "com.example.action.MEDICATION_REMINDER"
        const val ACTION_MARK_TAKEN = "com.example.action.MARK_MEDICATION_TAKEN"
        const val ACTION_CHECK_MISSED = "com.example.action.CHECK_MISSED_MEDICATION"

        const val EXTRA_MED_ID = "extra_med_id"
        const val EXTRA_ELDER_ID = "extra_elder_id"
        const val EXTRA_MED_NAME = "extra_med_name"
        const val EXTRA_MED_DOSAGE = "extra_med_dosage"
        const val EXTRA_MED_HOUR = "extra_med_hour"
        const val EXTRA_MED_MINUTE = "extra_med_minute"
        const val EXTRA_DAILY_REPEAT = "extra_daily_repeat"
    }
}
