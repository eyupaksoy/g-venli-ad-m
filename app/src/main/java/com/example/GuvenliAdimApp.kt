package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class GuvenliAdimApp : Application() {

    override fun onCreate() {
        super.onCreate()
        configureFirestoreOfflinePersistence()
        createNotificationChannels()
    }

    private fun configureFirestoreOfflinePersistence() {
        runCatching {
            val databaseId = getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(
                    PersistentCacheSettings.newBuilder()
                        .setSizeBytes(50L * 1024L * 1024L)
                        .build()
                )
                .build()
            db.firestoreSettings = settings
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val monitoringChannel = NotificationChannel(
            CHANNEL_MONITORING,
            getString(R.string.channel_monitoring_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Arka planda hareketlilik takibinin aktif olduğunu gösterir."
            setShowBadge(false)
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val checkInChannel = NotificationChannel(
            CHANNEL_CHECKIN,
            getString(R.string.channel_checkin_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Uzun süre hareketsizlik algılandığında yaşlı kullanıcıya sorulan kontrol bildirimi."
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 250, 500)
            setSound(alarmSound, alarmAttrs)
        }

        val medicationChannel = NotificationChannel(
            CHANNEL_MEDICATION,
            getString(R.string.channel_medication_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Zamanı gelen ilaç hatırlatmaları."
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
            setSound(alarmSound, alarmAttrs)
        }

        val familyAlertChannel = NotificationChannel(
            CHANNEL_FAMILY_ALERT,
            getString(R.string.channel_family_alert_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Yaşlı yakınınız kontrol bildirimine yanıt vermediğinde veya ilaç kaçırdığında gelen uyarılar."
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 200, 600, 200, 600)
            setSound(alarmSound, alarmAttrs)
        }

        manager.createNotificationChannels(
            listOf(monitoringChannel, checkInChannel, medicationChannel, familyAlertChannel)
        )
    }

    companion object {
        const val CHANNEL_MONITORING = "guvenli_adim_monitoring"
        const val CHANNEL_CHECKIN = "guvenli_adim_checkin"
        const val CHANNEL_MEDICATION = "guvenli_adim_medication"
        const val CHANNEL_FAMILY_ALERT = "guvenli_adim_family_alert"
    }
}
