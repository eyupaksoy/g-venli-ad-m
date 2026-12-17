package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.CareRepository

private enum class MedTab(val title: String) {
    SCHEDULE("Bugün"),
    HISTORY("Aldıklarım"),
    MISSED("Kaçırdıklarım")
}

@Composable
fun MedicationsScreen(
    profile: UserProfile,
    medications: List<Medication>,
    medicationLogs: List<MedicationLog>,
    onAddMedication: (name: String, dosage: String, hour: Int, minute: Int, dailyRepeat: Boolean, notes: String) -> Unit,
    onToggleMedicationActive: (Medication, Boolean) -> Unit,
    onDeleteMedication: (Medication) -> Unit,
    onMarkTaken: (Medication) -> Unit
) {
    val isElderly = profile.roleEnum() == UserRole.ELDERLY
    var selectedTab by remember { mutableStateOf(MedTab.SCHEDULE) }
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDeleteMed by remember { mutableStateOf<Medication?>(null) }

    val todayKey = CareRepository.todayDateKey()
    val takenTodayIds = medicationLogs
        .filter { it.scheduledDateKey == todayKey && it.statusEnum() == MedicationLogStatus.TAKEN }
        .map { it.medicationId }
        .toSet()

    val missedLogs = medicationLogs.filter { it.statusEnum() == MedicationLogStatus.MISSED }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (isElderly) {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(28.dp)) },
                    text = { Text("Yeni İlaç Ekle", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.heightIn(min = 60.dp).testTag("add_medication_fab")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isElderly) "İlaçlarım" else "İlaç Takip Kayıtları",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MedTab.entries.forEach { tab ->
                    val countSuffix = if (tab == MedTab.MISSED && missedLogs.isNotEmpty()) " (${missedLogs.size})" else ""
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = {
                            Text(
                                text = "${tab.title}$countSuffix",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.heightIn(min = 50.dp)
                    )
                }
            }

            when (selectedTab) {
                MedTab.SCHEDULE -> {
                    if (medications.isEmpty()) {
                        EmptyMedicationsState(
                            isElderly = isElderly,
                            onAddClick = { showAddDialog = true }
                        )
                    } else {
                        val activeList = medications.filter { it.active }
                        val progress = if (activeList.isEmpty()) 0f
                        else (takenTodayIds.size.toFloat() / activeList.size.toFloat()).coerceIn(0f, 1f)

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "daily_progress") {
                                ElevatedCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.elevatedCardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    ),
                                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Bugünkü İlerleme",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = "${takenTodayIds.size} / ${activeList.size} alındı",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(CircleShape),
                                            color = MaterialTheme.colorScheme.tertiary,
                                            trackColor = MaterialTheme.colorScheme.surface,
                                            strokeCap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                            items(medications, key = { it.id }) { med ->
                                val takenToday = med.id in takenTodayIds
                                MedicationCard(
                                    med = med,
                                    isElderly = isElderly,
                                    takenToday = takenToday,
                                    onToggleActive = { onToggleMedicationActive(med, it) },
                                    onDelete = { pendingDeleteMed = med },
                                    onMarkTaken = { onMarkTaken(med) }
                                )
                            }
                            item { Spacer(Modifier.height(84.dp)) }
                        }
                    }
                }

                MedTab.HISTORY -> {
                    if (medicationLogs.isEmpty()) {
                        EmptyHistoryCard("Henüz alınmış ilaç kaydı yok.")
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(medicationLogs, key = { it.id }) { log ->
                                MedicationLogCard(log = log)
                            }
                        }
                    }
                }

                MedTab.MISSED -> {
                    if (missedLogs.isEmpty()) {
                        EmptyHistoryCard("Harika! Kaçırılan ilacınız yok.")
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(missedLogs, key = { it.id }) { log ->
                                MedicationLogCard(log = log)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMedicationDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, dosage, hour, minute, dailyRepeat, notes ->
                onAddMedication(name, dosage, hour, minute, dailyRepeat, notes)
                showAddDialog = false
            }
        )
    }

    pendingDeleteMed?.let { medToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMed = null },
            title = { Text("İlacı Sileyim Mi?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "${medToDelete.name} (${medToDelete.formattedTime()}) hatırlatması silinecek. Emin misiniz?",
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMedication(medToDelete)
                        pendingDeleteMed = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 50.dp)
                ) {
                    Text("Evet, Sil")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { pendingDeleteMed = null },
                    modifier = Modifier.heightIn(min = 50.dp)
                ) {
                    Text("Vazgeç")
                }
            }
        )
    }
}

@Composable
private fun MedicationCard(
    med: Medication,
    isElderly: Boolean,
    takenToday: Boolean,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onMarkTaken: () -> Unit
) {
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
            // Header row: Clock badge + medication title + family status pill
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = med.formattedTime(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = med.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val subtitle = buildString {
                            if (med.dosage.isNotBlank()) append(med.dosage)
                            if (med.dailyRepeat) {
                                if (isNotEmpty()) append(" • ")
                                append("Her gün tekrar")
                            }
                        }
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!isElderly) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = if (takenToday) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = if (takenToday) "Alındı ✓" else "Bekleniyor",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (takenToday) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (med.notes.isNotBlank()) {
                Text(
                    text = "Not: ${med.notes}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Full-width elderly controls stacked cleanly below the header row
            if (isElderly) {
                if (takenToday) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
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
                        onClick = onMarkTaken,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 62.dp)
                            .testTag("took_med_button_${med.id}"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("İLACIMI ALDIM", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Switch(checked = med.active, onCheckedChange = onToggleActive)
                        Text(
                            text = if (med.active) "Hatırlat" else "Duraklatıldı",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sil", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun MedicationLogCard(log: MedicationLog) {
    val status = log.statusEnum()
    val container = when (status) {
        MedicationLogStatus.TAKEN -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
        MedicationLogStatus.MISSED -> MaterialTheme.colorScheme.errorContainer
        MedicationLogStatus.PENDING -> MaterialTheme.colorScheme.surface
    }
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = container),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (status == MedicationLogStatus.MISSED) Icons.Default.Warning else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (status == MedicationLogStatus.MISSED) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.tertiary
                )
                Column {
                    Text(
                        text = log.medicationName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${log.scheduledDateKey} • Planlanan ${log.formattedScheduledTime()}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (log.takenAtEpochMs != null) {
                        Text(
                            text = "Alındığı saat: ${formatFullDateTime(log.takenAtEpochMs)}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
            Text(
                text = status.displayLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun EmptyMedicationsState(
    isElderly: Boolean,
    onAddClick: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_meds_empty),
                contentDescription = "İlaç kutusu görseli",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Crop
            )
            Text(
                text = if (isElderly) "Henüz ilaç hatırlatması eklemediniz."
                else "Yakınınız henüz ilaç hatırlatması eklememiş.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (isElderly) {
                Button(
                    onClick = onAddClick,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("İlk İlacımı Ekle", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EmptyHistoryCard(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(24.dp),
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddMedicationDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, dosage: String, hour: Int, minute: Int, dailyRepeat: Boolean, notes: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var dosage by remember { mutableStateOf("1 Hap") }
    var hour by remember { mutableIntStateOf(8) }
    var minute by remember { mutableIntStateOf(0) }
    var dailyRepeat by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yeni İlaç Ekle", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("İlaç Adı *") },
                    placeholder = { Text("Örn. Tansiyon İlacı") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().testTag("med_name_input")
                )
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it.take(60) },
                    label = { Text("Ne Kadar?") },
                    placeholder = { Text("Örn. 1 Hap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Hangi Vakit?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Sabah (08:00)" to 8,
                        "Öğle (13:00)" to 13,
                        "Akşam (20:00)" to 20,
                        "Gece (22:00)" to 22
                    ).forEach { (label, presetHour) ->
                        FilterChip(
                            selected = hour == presetHour && minute == 0,
                            onClick = {
                                hour = presetHour
                                minute = 0
                            },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Text(
                    text = "Seçili Saat: %02d:%02d".format(hour, minute),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                TimeStepRow(
                    label = "Saat",
                    valueText = "%02d".format(hour),
                    onMinus = { hour = (hour + 23) % 24 },
                    onPlus = { hour = (hour + 1) % 24 }
                )
                TimeStepRow(
                    label = "Dakika",
                    valueText = "%02d".format(minute),
                    onMinus = { minute = (minute + 55) % 60 },
                    onPlus = { minute = (minute + 5) % 60 }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Her Gün Hatırlat", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = dailyRepeat, onCheckedChange = { dailyRepeat = it })
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(200) },
                    label = { Text("Not (İsteğe Bağlı)") },
                    placeholder = { Text("Örn. Tok karnına") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, dosage, hour, minute, dailyRepeat, notes) },
                enabled = name.isNotBlank(),
                modifier = Modifier.heightIn(min = 52.dp).testTag("save_medication_button")
            ) {
                Text("Kaydet", style = MaterialTheme.typography.titleMedium)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 52.dp)
            ) {
                Text("İptal", style = MaterialTheme.typography.titleMedium)
            }
        }
    )
}

@Composable
private fun TimeStepRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onMinus,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            ) {
                Text("-", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 36.dp)
            )
            OutlinedButton(
                onClick = onPlus,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            ) {
                Text("+", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}
