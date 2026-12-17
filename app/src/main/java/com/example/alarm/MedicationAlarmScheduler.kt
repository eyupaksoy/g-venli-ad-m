package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.local.CachedMedicationAlarm
import com.example.receiver.MedicationAlarmReceiver
import java.util.Calendar

class MedicationAlarmScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExact(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAll(medications: List<CachedMedicationAlarm>) {
        medications.forEach { med ->
            if (med.active) {
                scheduleMedication(med)
            } else {
                cancelMedication(med.id)
            }
        }
    }

    fun scheduleMedication(med: CachedMedicationAlarm, forceNextDay: Boolean = false) {
        if (!med.active) return

        val triggerCalendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, med.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, med.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (forceNextDay || timeInMillis <= System.currentTimeMillis() + 1_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val reminderIntent = Intent(appContext, MedicationAlarmReceiver::class.java).apply {
            action = MedicationAlarmReceiver.ACTION_MEDICATION_REMINDER
            putExtra(MedicationAlarmReceiver.EXTRA_MED_ID, med.id)
            putExtra(MedicationAlarmReceiver.EXTRA_ELDER_ID, med.elderId)
            putExtra(MedicationAlarmReceiver.EXTRA_MED_NAME, med.name)
            putExtra(MedicationAlarmReceiver.EXTRA_MED_DOSAGE, med.dosage)
            putExtra(MedicationAlarmReceiver.EXTRA_MED_HOUR, med.hour)
            putExtra(MedicationAlarmReceiver.EXTRA_MED_MINUTE, med.minute)
            putExtra(MedicationAlarmReceiver.EXTRA_DAILY_REPEAT, med.dailyRepeat)
        }

        val requestCode = med.id.hashCode()
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCode,
            reminderIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleAlarm(triggerCalendar.timeInMillis, pendingIntent)

        // Schedule a missed-dose check 30 minutes after reminder trigger
        val missedTriggerMs = triggerCalendar.timeInMillis + MISSED_CHECK_DELAY_MS
        val missedIntent = Intent(appContext, MedicationAlarmReceiver::class.java).apply {
            action = MedicationAlarmReceiver.ACTION_CHECK_MISSED
            putExtra(MedicationAlarmReceiver.EXTRA_MED_ID, med.id)
            putExtra(MedicationAlarmReceiver.EXTRA_ELDER_ID, med.elderId)
            putExtra(MedicationAlarmReceiver.EXTRA_MED_NAME, med.name)
            putExtra(MedicationAlarmReceiver.EXTRA_MED_HOUR, med.hour)
            putExtra(MedicationAlarmReceiver.EXTRA_MED_MINUTE, med.minute)
        }
        val missedPendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCode + MISSED_OFFSET,
            missedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarm(missedTriggerMs, missedPendingIntent)
    }

    fun cancelMedication(medicationId: String) {
        val requestCode = medicationId.hashCode()
        val reminderIntent = Intent(appContext, MedicationAlarmReceiver::class.java).apply {
            action = MedicationAlarmReceiver.ACTION_MEDICATION_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCode,
            reminderIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }

        val missedIntent = Intent(appContext, MedicationAlarmReceiver::class.java).apply {
            action = MedicationAlarmReceiver.ACTION_CHECK_MISSED
        }
        val missedPendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCode + MISSED_OFFSET,
            missedIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (missedPendingIntent != null) {
            alarmManager.cancel(missedPendingIntent)
            missedPendingIntent.cancel()
        }
    }

    private fun scheduleAlarm(triggerAtMillis: Long, pendingIntent: PendingIntent) {
        try {
            if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm permission denied, falling back to inexact allowWhileIdle", se)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    companion object {
        private const val TAG = "MedAlarmScheduler"
        private const val MISSED_CHECK_DELAY_MS = 30L * 60L * 1000L
        private const val MISSED_OFFSET = 10_000
    }
}
