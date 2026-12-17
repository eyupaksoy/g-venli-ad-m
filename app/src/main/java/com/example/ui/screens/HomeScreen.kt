package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CaregiverLink
import com.example.data.model.EventSeverity
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.MobilityEvent
import com.example.data.model.MobilityState
import com.example.data.model.MobilityStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.CareRepository
import com.example.service.LiveSensorTelemetry
import com.example.ui.theme.TealGradientEnd
import com.example.ui.theme.TealPrimary
import com.example.ui.theme.TealPrimaryDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    profile: UserProfile,
    linkedElderProfile: UserProfile?,
    mobilityStatus: MobilityStatus?,
    liveTelemetry: LiveSensorTelemetry,
    medications: List<Medication>,
    medicationLogs: List<MedicationLog>,
    events: List<MobilityEvent>,
    caregivers: List<CaregiverLink>,
    isOnline: Boolean,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onConfirmOkay: () -> Unit,
    onMarkMedicationTaken: (Medication) -> Unit,
    onNavigateToMedications: () -> Unit,
    onNavigateToEvents: () -> Unit,
    onNavigateToFamily: () -> Unit,
    onNavigateToSettings: () -> Unit,
    voiceUnavailable: Boolean = false,
    isSpeaking: Boolean = false,
    onSpeakScreenSummary: () -> Unit = {},
    onNavigateToHelp: () -> Unit = {}
) {
    val isElderly = profile.roleEnum() == UserRole.ELDERLY
    val effectiveState = if (isElderly && liveTelemetry.serviceRunning) {
        liveTelemetry.state
    } else {
        mobilityStatus?.stateEnum() ?: if (profile.monitoringEnabled) MobilityState.ACTIVE else MobilityState.PAUSED
    }
    val monitoringActive = if (isElderly) {
        liveTelemetry.serviceRunning || (mobilityStatus?.monitoringActive == true)
    } else {
        mobilityStatus?.monitoringActive == true
    }
    val lastMotionMs = if (isElderly && liveTelemetry.serviceRunning) {
        liveTelemetry.lastMotionEpochMs
    } else {
        mobilityStatus?.lastMotionEpochMs ?: 0L
    }

    val todayKey = CareRepository.todayDateKey()
    val activeMeds = medications.filter { it.active }
    val takenTodayIds = medicationLogs
        .filter { it.scheduledDateKey == todayKey && it.statusEnum() == MedicationLogStatus.TAKEN }
        .map { it.medicationId }
        .toSet()
    val missedTodayCount = medicationLogs
        .count { it.scheduledDateKey == todayKey && it.statusEnum() == MedicationLogStatus.MISSED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Header + Live Mobility Protection Banner
        HeroProtectionCard(
            profile = profile,
            linkedElderProfile = linkedElderProfile,
            isElderly = isElderly,
            isOnline = isOnline,
            monitoringActive = monitoringActive,
            effectiveState = effectiveState,
            lastMotionMs = lastMotionMs,
            liveTelemetry = liveTelemetry,
            onStartMonitoring = onStartMonitoring,
            onStopMonitoring = onStopMonitoring,
            onNavigateToFamily = onNavigateToFamily
        )

        // Urgent Check-In Card when waiting for elderly user response
        if (isElderly && (effectiveState == MobilityState.CHECK_IN_SENT || effectiveState == MobilityState.ALERT_TRIGGERED)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.error)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.error,
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Text(
                            text = if (effectiveState == MobilityState.CHECK_IN_SENT) "İyi Misiniz?"
                            else "Ailenize Haber Verildi",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Uzun süredir telefonunuz hareket etmedi. İyiseniz aşağıdaki yeşil tuşa basın.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Button(
                        onClick = onConfirmOkay,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 72.dp)
                            .testTag("im_okay_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("İYİYİM", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    if (!voiceUnavailable) {
                        OutlinedButton(
                            onClick = onSpeakScreenSummary,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isSpeaking) "Sesi Durdur" else "Ne Yapmalıyım? (Sesli Dinle)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }

        // Quick Help & Voice Guidance Bar for Elderly Users
        if (isElderly) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onNavigateToHelp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 60.dp)
                        .testTag("open_help_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Nasıl Kullanılır?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!voiceUnavailable) {
                    OutlinedButton(
                        onClick = onSpeakScreenSummary,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 60.dp)
                            .testTag("home_voice_summary_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isSpeaking) "Durdur" else "Sesli Dinle",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Bento Glance Row: Medications + Family Quick Status
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ElevatedCard(
                onClick = onNavigateToMedications,
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconMedallion(
                        icon = Icons.Default.Medication,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = if (isElderly) "Bugünkü İlaç" else "İlaç Durumu",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (activeMeds.isEmpty()) "Kayıt yok" else "${takenTodayIds.size} / ${activeMeds.size}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val progress = if (activeMeds.isEmpty()) 0f
                    else (takenTodayIds.size.toFloat() / activeMeds.size.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            ElevatedCard(
                onClick = onNavigateToFamily,
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconMedallion(
                        icon = Icons.Default.FamilyRestroom,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = if (isElderly) "Aile Kodu" else "Bağlı Yakın",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isElderly) {
                            profile.pairingCode ?: "------"
                        } else {
                            linkedElderProfile?.displayName ?: profile.linkedElderName ?: "Bağlı Yok"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = if (isElderly) {
                            if (caregivers.isEmpty()) "Henüz bağlı yok" else "${caregivers.size} kişi bağlı"
                        } else {
                            if (profile.linkedElderId.isNullOrBlank()) "Kodla bağlanın" else "Canlı takip aktif"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // Section 2: Bugünkü İlaçlarım
        ModernSectionCard(
            title = if (isElderly) "Bugünkü İlaçlarım" else "İlaç Hatırlatmaları",
            subtitle = if (activeMeds.isEmpty()) {
                if (isElderly) "Düzenli ilaçlarınızı ekleyin" else "Kayıtlı ilaç yok"
            } else if (isElderly) {
                "Bugün ${activeMeds.size} ilacınızdan ${takenTodayIds.size} tanesini aldınız"
            } else {
                "Bugün ${takenTodayIds.size}/${activeMeds.size} alındı" +
                    if (missedTodayCount > 0) " • $missedTodayCount kaçırıldı" else ""
            },
            icon = Icons.Default.Medication,
            iconBg = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            if (activeMeds.isEmpty()) {
                Text(
                    text = if (isElderly) "Henüz ilaç eklemediniz. Aşağıdaki butondan kolayca ilaç ekleyebilirsiniz."
                    else "Takip edilen ilaç kaydı bulunmuyor.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                activeMeds.take(3).forEach { med ->
                    val isTaken = med.id in takenTodayIds
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Schedule,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = med.formattedTime(),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = med.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (med.dosage.isNotBlank()) {
                                            Text(
                                                text = med.dosage,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (!isElderly) {
                                    Surface(
                                        color = if (isTaken) MaterialTheme.colorScheme.tertiaryContainer
                                        else MaterialTheme.colorScheme.secondaryContainer,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = if (isTaken) "Alındı ✓" else "Bekliyor",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isTaken) MaterialTheme.colorScheme.onTertiaryContainer
                                            else MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                            if (isElderly) {
                                if (isTaken) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "Bugün Alındı",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = { onMarkMedicationTaken(med) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.tertiary,
                                            contentColor = MaterialTheme.colorScheme.onTertiary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 58.dp)
                                            .testTag("home_took_med_${med.id}"),
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "İLACIMI ALDIM",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onNavigateToMedications,
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Text(
                    text = if (isElderly) "Tüm İlaçlarım ve İlaç Ekle" else "Tüm İlaç Kayıtları",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }

        // Section 3: Son Bildirimler
        ModernSectionCard(
            title = "Son Bildirimler",
            subtitle = if (events.isEmpty()) "Yeni uyarı yok" else "Son hareket ve ilaç kayıtları",
            icon = Icons.Default.NotificationsActive,
            iconBg = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            if (events.isEmpty()) {
                Text(
                    text = if (isElderly) "Her şey yolunda, yeni bir uyarı yok." else "Henüz bildirim veya uyarı kaydı oluşmadı.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                events.take(2).forEach { event ->
                    val dotColor = when (event.severityEnum()) {
                        EventSeverity.ALERT -> MaterialTheme.colorScheme.error
                        EventSeverity.WARNING -> MaterialTheme.colorScheme.secondary
                        EventSeverity.INFO -> MaterialTheme.colorScheme.tertiary
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = event.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = event.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatClock(event.eventEpochMs),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onNavigateToEvents,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Text("Eski Bildirimleri Gör", style = MaterialTheme.typography.titleMedium)
            }
        }

        // Section 4: Aile Bağlantısı
        ModernSectionCard(
            title = if (isElderly) "Aile Bağlantım" else "Aile Bağlantısı",
            subtitle = if (isElderly) "Yakınlarınızla güvenli paylaşım" else "Eşleşme ve takip durumu",
            icon = Icons.Default.FamilyRestroom,
            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer
        ) {
            if (isElderly) {
                val spacedCode = (profile.pairingCode ?: "------").toCharArray().joinToString(" ")
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Aile Eşleşme Kodunuz",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = spacedCode,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Text(
                    text = if (caregivers.isEmpty()) "Yakınınız bu kodu kendi telefonuna yazarsa sizi görebilir."
                    else "Bağlı yakınlarınız: ${caregivers.joinToString { it.familyName }}",
                    style = MaterialTheme.typography.bodyLarge
                )
            } else {
                Text(
                    text = if (profile.linkedElderId.isNullOrBlank()) "Bağlı yaşlı yakını yok."
                    else "Bağlı Yakınınız: ${linkedElderProfile?.displayName ?: profile.linkedElderName ?: "Yakınınız"}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            OutlinedButton(
                onClick = onNavigateToFamily,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Text(
                    text = if (isElderly) "Aileme Kodumu Gönder" else "Aile Bağlantısını Yönet",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        // Section 5: Ayarlar ve Erişilebilirlik
        ModernSectionCard(
            title = if (isElderly) "Yazı Boyutu ve Ayarlar" else "Ayarlar ve Erişilebilirlik",
            subtitle = if (isElderly) "Yazı büyüklüğü ve takip süreleri" else "Sensör, tema ve sistem izinleri",
            icon = Icons.Default.Settings,
            iconBg = MaterialTheme.colorScheme.surfaceVariant,
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Text(
                text = if (isElderly) {
                    "Yazı boyutu: ${if (profile.largeTextMode) "Büyük" else "Normal"} • Kontrol süresi: ${profile.inactivityThresholdMinutes} dakika"
                } else {
                    "Hareketsizlik Eşiği: ${profile.inactivityThresholdMinutes} dk • Yanıt Süresi: ${profile.responseTimeoutSeconds} sn • ${profile.sensitivityEnum().displayTitle}"
                },
                style = MaterialTheme.typography.bodyLarge
            )
            OutlinedButton(
                onClick = onNavigateToSettings,
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Text(
                    text = if (isElderly) "Yazıyı Büyüt / Ayarları Değiştir" else "Hassasiyet, Tema ve İzin Ayarları",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        MedicalDisclaimerBanner()
    }
}

@Composable
private fun HeroProtectionCard(
    profile: UserProfile,
    linkedElderProfile: UserProfile?,
    isElderly: Boolean,
    isOnline: Boolean,
    monitoringActive: Boolean,
    effectiveState: MobilityState,
    lastMotionMs: Long,
    liveTelemetry: LiveSensorTelemetry,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onNavigateToFamily: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(TealPrimaryDark, TealPrimary, TealGradientEnd)
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF095956),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_brand_logo),
                            contentDescription = "Güvenli Adım logosu",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column {
                        Text(
                            text = "Merhaba, ${profile.displayName}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (isElderly) "Güvenli Adım • Kolay Görünüm"
                            else if (!profile.linkedElderId.isNullOrBlank()) "Takip: ${linkedElderProfile?.displayName ?: profile.linkedElderName ?: "Yakınınız"}"
                            else "Aile Üyesi Ekranı",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
                Surface(
                    color = Color.White.copy(alpha = 0.18f),
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            contentDescription = if (isOnline) "İnternet var" else "İnternet yok",
                            modifier = Modifier.size(18.dp),
                            tint = Color.White
                        )
                        Text(
                            text = if (isOnline) "İnternet Var" else "İnternet Yok",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }

            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val indicatorColor = when {
                            effectiveState == MobilityState.ALERT_TRIGGERED -> Color(0xFFFF8A75)
                            effectiveState == MobilityState.CHECK_IN_SENT || effectiveState == MobilityState.IDLE_WARNING -> Color(0xFFFFD166)
                            monitoringActive -> Color(0xFF6EF3B0)
                            else -> Color.White.copy(alpha = 0.55f)
                        }
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(indicatorColor)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (isElderly) {
                                when {
                                    !monitoringActive -> "Hareket Takibi Kapalı"
                                    effectiveState == MobilityState.ACTIVE -> "Takip Açık — Her Şey Yolunda"
                                    effectiveState == MobilityState.IDLE_WARNING -> "Takip Açık — Hareket Bekleniyor"
                                    effectiveState == MobilityState.CHECK_IN_SENT -> "Size 'İyi Misiniz?' Soruldu"
                                    effectiveState == MobilityState.ALERT_TRIGGERED -> "Ailenize Haber Verildi"
                                    else -> "Hareket Takibi Kapalı"
                                }
                            } else {
                                effectiveState.displayLabel
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(
                        text = if (isElderly) {
                            if (monitoringActive) {
                                if (liveTelemetry.serviceRunning && !liveTelemetry.sensorAvailable) {
                                    "Bu telefonda hareket algılayıcı bulunamadı."
                                } else if (lastMotionMs > 0L) {
                                    "En son hareket: ${formatRelativeTime(lastMotionMs)}"
                                } else {
                                    "Telefonunuz hareketlerinizi sessizce takip ediyor."
                                }
                            } else {
                                "Açarsanız uzun süre hareket etmediğinizde ailenize haber verilir."
                            }
                        } else {
                            if (profile.linkedElderId.isNullOrBlank()) {
                                "Yakınınızın kodunu girerek canlı takibe başlayın."
                            } else if (lastMotionMs > 0L) {
                                "Son hareket: ${formatRelativeTime(lastMotionMs)} (${formatClock(lastMotionMs)})"
                            } else {
                                "Hareket bilgisi bekleniyor."
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            if (isElderly) {
                Button(
                    onClick = { if (monitoringActive) onStopMonitoring() else onStartMonitoring() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (monitoringActive) MaterialTheme.colorScheme.errorContainer else Color.White,
                        contentColor = if (monitoringActive) MaterialTheme.colorScheme.onErrorContainer else TealPrimaryDark
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .testTag(if (monitoringActive) "stop_monitoring_button" else "start_monitoring_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(
                        imageVector = if (monitoringActive) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (monitoringActive) "TAKİBİ DURDUR" else "TAKİBİ BAŞLAT",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else if (profile.linkedElderId.isNullOrBlank()) {
                Button(
                    onClick = onNavigateToFamily,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = TealPrimaryDark
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Text("Aile Bağlantısı Kur", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ModernSectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    content: @Composable () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconMedallion(icon = icon, containerColor = iconBg, iconTint = iconTint)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

@Composable
fun IconMedallion(
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

fun formatClock(epochMs: Long): String {
    if (epochMs <= 0L) return "--:--"
    return SimpleDateFormat("HH:mm", Locale.forLanguageTag("tr-TR")).format(Date(epochMs))
}

fun formatFullDateTime(epochMs: Long): String {
    if (epochMs <= 0L) return "-"
    return SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("tr-TR")).format(Date(epochMs))
}

fun formatRelativeTime(epochMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - epochMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "$diffSec sn önce"
        diffSec < 3600L -> "${diffSec / 60L} dk önce"
        else -> "${diffSec / 3600L} sa önce"
    }
}
