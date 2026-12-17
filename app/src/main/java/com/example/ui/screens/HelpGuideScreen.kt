package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.TealGradientEnd
import com.example.ui.theme.TealPrimary
import com.example.ui.theme.TealPrimaryDark
import com.example.util.SeniorVoiceGuide

private data class GuideStepItem(
    val number: String,
    val title: String,
    val description: String,
    val spokenText: String,
    val icon: ImageVector
)

private val ELDER_GUIDE_STEPS = listOf(
    GuideStepItem(
        number = "1",
        title = "Güvende Olduğunuzu Bildirin",
        description = "Ana ekrandaki 'TAKİBİ BAŞLAT' tuşuna basın. Uzun süre hareket etmezseniz telefon size 'İyi misiniz?' diye sorar. Yeşil 'İYİYİM' tuşuna basmanız yeterlidir.",
        spokenText = "Birinci adım: Ana ekrandaki Takibi Başlat tuşuna basın. Uzun süre hareket etmezseniz telefon size İyi misiniz diye sorar. İyiseniz büyük yeşil İyiyim tuşuna basmanız yeterlidir.",
        icon = Icons.AutoMirrored.Filled.DirectionsWalk
    ),
    GuideStepItem(
        number = "2",
        title = "İlacınızı Tek Tuşla İşaretleyin",
        description = "İlaç saati gelince telefonunuz sesle uyarır. İlacınızı içtikten sonra büyük yeşil 'İLACIMI ALDIM' tuşuna basın. Aileniz de ilacınızı aldığınızı görür.",
        spokenText = "İkinci adım: İlaç saati gelince telefonunuz sesle uyarır. İlacınızı içtikten sonra büyük yeşil İlacımı Aldım tuşuna basın.",
        icon = Icons.Default.Medication
    ),
    GuideStepItem(
        number = "3",
        title = "Ailenizi Telefonunuza Bağlayın",
        description = "Alt menüden 'Ailem' yazan yere basın. Oradaki 6 haneli kodu çocuğunuza veya bir yakınınıza gönderin. Onlar kodu yazınca durumunuzu görebilir.",
        spokenText = "Üçüncü adım: Alt menüden Ailem yazan yere basın. Oradaki altı haneli kodu çocuğunuza veya bir yakınınıza gönderin.",
        icon = Icons.Default.FamilyRestroom
    ),
    GuideStepItem(
        number = "4",
        title = "Yanlış Basmaktan Korkmayın",
        description = "Önemli bir şeyi silmeden önce telefon size mutlaka 'Emin misiniz?' diye sorar. Başka ekrana geçerseniz 'Ana Ekran' tuşuna basarak başa dönebilirsiniz.",
        spokenText = "Dördüncü adım: Yanlış basmaktan hiç korkmayın. Bir şeyi silmeden önce telefon size mutlaka emin misiniz diye sorar. Geri dönmek için her zaman Ana Ekran tuşuna basın.",
        icon = Icons.Default.Shield
    )
)

@Composable
fun HelpGuideScreen(
    voiceGuide: SeniorVoiceGuide,
    onBackToHome: () -> Unit,
    onReplayWelcomeTour: () -> Unit
) {
    val context = LocalContext.current
    val fullGuideScript = remember {
        ELDER_GUIDE_STEPS.joinToString(" ") { it.spokenText }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedButton(
            onClick = {
                voiceGuide.stop()
                onBackToHome()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .testTag("help_back_home_button"),
            shape = MaterialTheme.shapes.large
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Ana Ekrana Dön", style = MaterialTheme.typography.titleMedium)
        }

        // Voice Assistant Hero Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(TealPrimaryDark, TealPrimary, TealGradientEnd)))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = CircleShape,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kolay Kullanım Rehberi",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Okumak zor gelirse aşağıdan sesli dinleyebilirsiniz",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }

                Button(
                    onClick = {
                        if (voiceGuide.isSpeaking) voiceGuide.stop()
                        else voiceGuide.speak(fullGuideScript)
                    },
                    enabled = !voiceGuide.unavailable,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = TealPrimaryDark
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .testTag("help_listen_all_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(
                        imageVector = if (voiceGuide.isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (voiceGuide.isSpeaking) "SESİ DURDUR" else "HEPSİNİ SESLİ DİNLE",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (voiceGuide.unavailable) {
                    Text(
                        text = "Bu cihazda sesli okuma motoru bulunamadı; aşağıdaki adımları okuyarak takip edebilirsiniz.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // 4 Step Cards
        ELDER_GUIDE_STEPS.forEach { step ->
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
                            icon = step.icon,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${step.number}. ADIM",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = step.description,
                        style = MaterialTheme.typography.bodyLarge
                    )

                    if (!voiceGuide.unavailable) {
                        OutlinedButton(
                            onClick = { voiceGuide.speak(step.spokenText) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Bu Adımı Sesli Dinle", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }

        // Quick Support & Emergency Helper Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Yardım İsteme ve Acil Durum",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Zorlanırsanız çocuğunuza mesaj atabilir veya acil bir durumda 112 ekranını açabilirsiniz.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Button(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Güvenli Adım uygulamasından yazıyorum, bana telefon açıp yardımcı olur musun?"
                            )
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Yakınına Mesaj Gönder"))
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Aileme Yardım Mesajı Gönder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("112 Acil Yardım Ekranını Aç", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onReplayWelcomeTour,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Kısa Tanıtım Turunu Aç", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun ElderWelcomeTourDialog(
    voiceGuide: SeniorVoiceGuide,
    onDismiss: () -> Unit
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val steps = listOf(
        Triple(
            "Hoş Geldiniz! Her Şey Çok Kolay",
            "Bu uygulama sizin için büyük yazılar ve tek tuşlarla hazırlandı. Korkmadan kullanabilirsiniz.",
            Icons.Default.Shield
        ),
        Triple(
            "İlaç ve 'İyiyim' Butonları",
            "İlacınızı içtiğinizde yeşil 'İLACIMI ALDIM' tuşuna, telefon size sorduğunda 'İYİYİM' tuşuna basmanız yeterlidir.",
            Icons.Default.CheckCircle
        ),
        Triple(
            "Takıldığınızda 'Yardım' Tuşuna Basın",
            "Ana ekranın üstündeki 'Nasıl Kullanılır?' tuşuna basarsanız telefon size her şeyi sesli anlatır.",
            Icons.AutoMirrored.Filled.VolumeUp
        )
    )
    val (title, body, icon) = steps[stepIndex]

    AlertDialog(
        onDismissRequest = {
            voiceGuide.stop()
            onDismiss()
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconMedallion(
                    icon = icon,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "${stepIndex + 1}/3 • $title",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    steps.indices.forEach { idx ->
                        Box(
                            modifier = Modifier
                                .size(if (idx == stepIndex) 12.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx == stepIndex) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline
                                )
                        )
                    }
                }
                if (!voiceGuide.unavailable) {
                    OutlinedButton(
                        onClick = { voiceGuide.speak("$title. $body") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sesli Dinle")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    voiceGuide.stop()
                    if (stepIndex < steps.lastIndex) {
                        stepIndex++
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.heightIn(min = 52.dp).testTag("tour_next_button")
            ) {
                Text(
                    text = if (stepIndex < steps.lastIndex) "İleri" else "Anladım, Başla",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (stepIndex < steps.lastIndex) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    voiceGuide.stop()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 52.dp)
            ) {
                Text("Kapat", style = MaterialTheme.typography.titleMedium)
            }
        }
    )
}
