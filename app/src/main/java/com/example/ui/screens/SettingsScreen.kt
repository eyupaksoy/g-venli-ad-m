package com.example.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.SensitivityLevel
import com.example.data.model.UserProfile
import com.example.data.model.UserRole

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfile,
    isBusy: Boolean,
    onSaveSettings: (
        displayName: String,
        inactivityMinutes: Long,
        responseTimeoutSeconds: Long,
        sensitivity: SensitivityLevel,
        highContrast: Boolean,
        largeText: Boolean,
        darkTheme: Boolean
    ) -> Unit,
    onRequestPermissions: () -> Unit,
    onSignOut: () -> Unit,
    onBackToHome: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val isElderly = profile.roleEnum() == UserRole.ELDERLY
    var confirmSignOut by remember { mutableStateOf(false) }

    var displayName by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var thresholdMinutes by remember(profile.inactivityThresholdMinutes) {
        mutableLongStateOf(profile.inactivityThresholdMinutes)
    }
    var timeoutSeconds by remember(profile.responseTimeoutSeconds) {
        mutableLongStateOf(profile.responseTimeoutSeconds)
    }
    var sensitivity by remember(profile.sensitivityLevel) {
        mutableStateOf(profile.sensitivityEnum())
    }
    var highContrast by remember(profile.highContrastMode) { mutableStateOf(profile.highContrastMode) }
    var largeText by remember(profile.largeTextMode) { mutableStateOf(profile.largeTextMode) }
    var darkTheme by remember(profile.darkThemeMode) { mutableStateOf(profile.darkThemeMode) }

    val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true

    val activityGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    } else true

    val exactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    } else true

    val ignoringBatteryOpts = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (onBackToHome != null) {
            OutlinedButton(
                onClick = onBackToHome,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ana Ekrana Dön", style = MaterialTheme.typography.titleMedium)
            }
        }

        Text(
            text = if (isElderly) "Yazı Boyutu ve Ayarlar" else "Ayarlar ve Erişilebilirlik",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconMedallion(
                        icon = Icons.Default.Visibility,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = if (isElderly) "Yazı ve Ekran Görünümü" else "Görünüm ve Erişilebilirlik",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                SettingToggleRow("Büyük Yazılar", largeText) { largeText = it }
                SettingToggleRow("Çok Net Renkler (Yüksek Kontrast)", highContrast) { highContrast = it }
                SettingToggleRow("Koyu Ekran (Gece Modu)", darkTheme) { darkTheme = it }
            }
        }

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconMedallion(
                        icon = Icons.Default.Person,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text("Adınız", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(60) },
                    label = { Text("Ad Soyad") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (isElderly) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconMedallion(
                            icon = Icons.Default.Timer,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Hareket Takip Süreleri",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Ne kadar süre hareket olmazsa size 'İyi misiniz?' diye soralım?",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1L, 15L, 30L, 60L, 120L).forEach { mins ->
                            val label = when (mins) {
                                1L -> "1 dk (Deneme)"
                                60L -> "1 saat"
                                120L -> "2 saat"
                                else -> "$mins dakika"
                            }
                            FilterChip(
                                selected = thresholdMinutes == mins,
                                onClick = { thresholdMinutes = mins },
                                label = { Text(label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Text(
                        text = "Cevap vermezseniz ailenize kaç saniye sonra haber verelim?",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15L, 30L, 60L, 120L).forEach { secs ->
                            val label = when (secs) {
                                60L -> "1 dakika"
                                120L -> "2 dakika"
                                else -> "$secs saniye"
                            }
                            FilterChip(
                                selected = timeoutSeconds == secs,
                                onClick = { timeoutSeconds = secs },
                                label = { Text(label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Text(
                        text = "Telefon hareketinizi nasıl algılasın?",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SensitivityLevel.entries.forEach { level ->
                            val label = when (level) {
                                SensitivityLevel.LOW -> "Az Hassas — Sadece yürüyünce algılar"
                                SensitivityLevel.MEDIUM -> "Normal (Önerilen) — Ev içi hareketler için"
                                SensitivityLevel.HIGH -> "Çok Hassas — Hafif dokunuşta bile algılar"
                            }
                            FilterChip(
                                selected = sensitivity == level,
                                onClick = { sensitivity = level },
                                label = { Text(label) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                onSaveSettings(
                    displayName,
                    thresholdMinutes,
                    timeoutSeconds,
                    sensitivity,
                    highContrast,
                    largeText,
                    darkTheme
                )
            },
            enabled = !isBusy && displayName.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .testTag("save_settings_button"),
            shape = MaterialTheme.shapes.large
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Ayarları Kaydet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        // System Permissions & Background Reliability
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconMedallion(
                        icon = Icons.Default.Security,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        iconTint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isElderly) "Telefon İzinleri" else "Arka Plan ve Sistem İzinleri",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Sesli Bildirimler: ${if (notificationsGranted) "Açık ✓" else "İzin Gerekli"}\n" +
                        "Hareket Algılama: ${if (activityGranted) "Açık ✓" else "İzin Gerekli"}\n" +
                        "İlaç Alarmı: ${if (exactAlarmGranted) "Açık ✓" else "Ayar Gerekli"}\n" +
                        "Pil Kısıtlamasız Çalışma: ${if (ignoringBatteryOpts) "Açık ✓" else "Önerilir"}",
                    style = MaterialTheme.typography.bodyLarge
                )
                OutlinedButton(
                    onClick = onRequestPermissions,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("İzinleri Aç / Kontrol Et")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exactAlarmGranted) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("İlaç Alarm İznini Aç")
                    }
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Default.BatteryChargingFull, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Pil Tasarrufu Ayarını Aç")
                }
            }
        }

        MedicalDisclaimerBanner()

        OutlinedButton(
            onClick = { confirmSignOut = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Hesaptan Çıkış Yap", style = MaterialTheme.typography.titleMedium)
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Hesaptan Çıkılsın Mı?") },
            text = { Text("Çıkış yaparsanız tekrar girmek için Google hesabınızı seçmeniz gerekir.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmSignOut = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Evet, Çık") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { confirmSignOut = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Vazgeç") }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
