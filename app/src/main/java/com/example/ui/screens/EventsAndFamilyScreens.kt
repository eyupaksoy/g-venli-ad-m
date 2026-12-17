package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CareEventType
import com.example.data.model.CaregiverLink
import com.example.data.model.EventSeverity
import com.example.data.model.MobilityEvent
import com.example.data.model.MobilityStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.TealGradientEnd
import com.example.ui.theme.TealPrimary
import com.example.ui.theme.TealPrimaryDark
import java.util.Locale

private enum class EventFilter(val label: String) {
    ALL("Hepsi"),
    ALERTS("Uyarılar"),
    MEDS("İlaçlar")
}

@Composable
fun EventsScreen(
    profile: UserProfile,
    events: List<MobilityEvent>,
    onAcknowledgeEvent: (MobilityEvent) -> Unit,
    onBackToHome: (() -> Unit)? = null
) {
    val isFamily = profile.roleEnum() == UserRole.FAMILY
    var filter by remember { mutableStateOf(EventFilter.ALL) }

    val filteredEvents = remember(events, filter) {
        when (filter) {
            EventFilter.ALL -> events
            EventFilter.ALERTS -> events.filter {
                it.severityEnum() == EventSeverity.ALERT || it.severityEnum() == EventSeverity.WARNING
            }
            EventFilter.MEDS -> events.filter {
                it.eventTypeEnum() == CareEventType.MEDICATION_TAKEN ||
                    it.eventTypeEnum() == CareEventType.MEDICATION_MISSED
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
            text = if (isFamily) "Bildirim ve Uyarı Geçmişi" else "Son Bildirimlerim",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EventFilter.entries.forEach { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text(item.label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.heightIn(min = 50.dp)
                )
            }
        }

        if (filteredEvents.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(
                        text = if (isFamily) "Bu kategoride henüz bildirim kaydı bulunmuyor."
                        else "Henüz hiç uyarı veya bildirim yok.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredEvents, key = { it.id }) { event ->
                    val severity = event.severityEnum()
                    val accentColor = when (severity) {
                        EventSeverity.ALERT -> MaterialTheme.colorScheme.error
                        EventSeverity.WARNING -> MaterialTheme.colorScheme.secondary
                        EventSeverity.INFO -> MaterialTheme.colorScheme.primary
                    }
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = when (severity) {
                                EventSeverity.ALERT -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                EventSeverity.WARNING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                EventSeverity.INFO -> MaterialTheme.colorScheme.surface
                            }
                        ),
                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .fillMaxHeight()
                                    .background(accentColor)
                            )
                            Column(
                                modifier = Modifier.weight(1f).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = when (severity) {
                                                EventSeverity.ALERT, EventSeverity.WARNING -> Icons.Default.Warning
                                                EventSeverity.INFO -> Icons.Default.Info
                                            },
                                            contentDescription = null,
                                            tint = accentColor
                                        )
                                        Text(
                                            text = event.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = formatFullDateTime(event.eventEpochMs),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }

                                Text(
                                    text = event.message,
                                    style = MaterialTheme.typography.bodyLarge
                                )

                                if (isFamily && !event.acknowledgedByFamily && severity != EventSeverity.INFO) {
                                    OutlinedButton(
                                        onClick = { onAcknowledgeEvent(event) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.DoneAll, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Görüldü Olarak İşaretle")
                                    }
                                } else if (event.acknowledgedByFamily) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.tertiary
                                        )
                                        Text(
                                            text = "Aile tarafından görüldü",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FamilyScreen(
    profile: UserProfile,
    linkedElderProfile: UserProfile?,
    linkedElderStatus: MobilityStatus?,
    caregivers: List<CaregiverLink>,
    isBusy: Boolean,
    onRegenerateCode: () -> Unit,
    onPairWithCode: (code: String, relationLabel: String) -> Unit,
    onRemoveCaregiver: (CaregiverLink) -> Unit,
    onUnpairSelf: (elderId: String) -> Unit
) {
    val context = LocalContext.current
    val isElderly = profile.roleEnum() == UserRole.ELDERLY
    var confirmRegenerateCode by remember { mutableStateOf(false) }
    var pendingRemoveLink by remember { mutableStateOf<CaregiverLink?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = if (isElderly) "Ailem" else "Aile Bağlantısı",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        if (isElderly) {
            val code = profile.pairingCode ?: "------"
            val spacedCode = code.toCharArray().joinToString(" ")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(TealPrimaryDark, TealPrimary, TealGradientEnd)))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Aile Eşleşme Kodunuz",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Surface(
                        color = Color.White,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = spacedCode,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = TealPrimaryDark,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 18.dp)
                        )
                    }
                    Text(
                        text = "Yakınınız bu kodu kendi telefonuna yazarsa durumunuzu görebilir ve size yardımcı olabilir.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Güvenli Adım aile eşleşme kodum: $code"
                                )
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Kodu Ailene Gönder"))
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = TealPrimaryDark
                        ),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Kodu Aileme Gönder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { confirmRegenerateCode = true },
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Yeni Kod Oluştur")
                    }
                }
            }

            Text(
                text = "Sizi Takip Eden Yakınlarınız (${caregivers.size})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (caregivers.isEmpty()) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = "Henüz kimse bağlanmadı. Yukarıdaki kodu çocuğunuza veya bir yakınınıza gönderin.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            } else {
                caregivers.forEach { link ->
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = link.familyName.firstOrNull()?.uppercase() ?: "A",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${link.familyName} (${link.relationLabel})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (link.familyEmail.isNotBlank()) {
                                    Text(
                                        text = link.familyEmail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { pendingRemoveLink = link }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "${link.familyName} bağlantısını kaldır",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            if (confirmRegenerateCode) {
                AlertDialog(
                    onDismissRequest = { confirmRegenerateCode = false },
                    title = { Text("Yeni Kod Oluşturulsun Mu?") },
                    text = { Text("Yeni bir kod oluşturulacak. Zaten bağlı olan yakınlarınızın bağlantısı kesilmez.") },
                    confirmButton = {
                        Button(
                            onClick = {
                                confirmRegenerateCode = false
                                onRegenerateCode()
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Evet, Oluştur") }
                    },
                    dismissButton = {
                        OutlinedButton(
                            onClick = { confirmRegenerateCode = false },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Vazgeç") }
                    }
                )
            }

            pendingRemoveLink?.let { link ->
                AlertDialog(
                    onDismissRequest = { pendingRemoveLink = null },
                    title = { Text("Bağlantı Kaldırılsın Mı?") },
                    text = { Text("${link.familyName} artık bildirimlerinizi göremeyecek.") },
                    confirmButton = {
                        Button(
                            onClick = {
                                onRemoveCaregiver(link)
                                pendingRemoveLink = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Evet, Kaldır") }
                    },
                    dismissButton = {
                        OutlinedButton(
                            onClick = { pendingRemoveLink = null },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Vazgeç") }
                    }
                )
            }
        } else {
            // FAMILY Role UI
            val linkedId = profile.linkedElderId
            if (linkedId.isNullOrBlank()) {
                var codeInput by remember { mutableStateOf("") }
                var relationInput by remember { mutableStateOf(profile.relationLabel ?: "Oğlu / Kızı") }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Yaşlı Yakınınızla Eşleşin",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Yaşlı yakınınızın ekranındaki 6 haneli eşleşme kodunu aşağıya girin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = {
                                codeInput = it.uppercase(Locale.ROOT).filter { ch -> ch.isLetterOrDigit() }.take(6)
                            },
                            label = { Text("6 Haneli Eşleşme Kodu") },
                            placeholder = { Text("Örn. K7M9P2") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("pair_code_input")
                        )
                        OutlinedTextField(
                            value = relationInput,
                            onValueChange = { relationInput = it.take(40) },
                            label = { Text("Yakınlık Derecesi") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onPairWithCode(codeInput, relationInput) },
                            enabled = !isBusy && codeInput.length == 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("pair_submit_button")
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Güvenli Eşleş", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Bağlı Yakınınız",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = linkedElderProfile?.displayName ?: profile.linkedElderName ?: "Yaşlı Yakınınız",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Durum: ${linkedElderStatus?.stateEnum()?.displayLabel ?: "Bekleniyor"}",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (linkedElderStatus != null && linkedElderStatus.lastMotionEpochMs > 0L) {
                            Text(
                                text = "Son hareket: ${formatFullDateTime(linkedElderStatus.lastMotionEpochMs)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        OutlinedButton(
                            onClick = { onUnpairSelf(linkedId) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Eşleşmeyi Sonlandır")
                        }
                    }
                }
            }
        }
    }
}
