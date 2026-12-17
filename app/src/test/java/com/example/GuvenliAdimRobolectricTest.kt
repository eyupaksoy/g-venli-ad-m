package com.example

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.MedicationAlarmScheduler
import com.example.data.local.CachedMedicationAlarm
import com.example.data.local.LocalCareStore
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.MobilityState
import com.example.data.model.MobilityStatus
import com.example.data.model.SensitivityLevel
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.CareRepository
import com.example.receiver.BootCompletedReceiver
import com.example.service.LiveSensorTelemetry
import com.example.ui.screens.FamilyScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MedicationsScreen
import com.example.ui.screens.RoleOnboardingScreen
import com.example.ui.theme.GuvenliAdimTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GuvenliAdimRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `local care store persists session, check-in state, and offline medication cache`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalCareStore(context)

        store.updateUserSession(
            elderId = "elder_1",
            elderName = "Fatma Hanım",
            role = UserRole.ELDERLY,
            linkedElderId = null,
            caregiverUids = listOf("fam_1"),
            thresholdMinutes = 20L,
            responseTimeoutSeconds = 45L,
            sensitivityLevel = SensitivityLevel.HIGH,
            monitoringEnabled = true
        )
        store.setPendingCheckIn("chk_1", System.currentTimeMillis() + 45_000L)

        val snap1 = store.getMonitoringSnapshot()
        assertEquals("elder_1", snap1.elderId)
        assertEquals(MobilityState.CHECK_IN_SENT, snap1.mobilityState)
        assertEquals(20L, snap1.thresholdMinutes)

        store.resolveCheckInOkay()
        val snap2 = store.getMonitoringSnapshot()
        assertEquals(MobilityState.ACTIVE, snap2.mobilityState)
        assertEquals("", snap2.pendingCheckInId)

        val meds = listOf(
            CachedMedicationAlarm(
                id = "med_1",
                elderId = "elder_1",
                name = "Kalp İlacı",
                dosage = "1 Tablet",
                hour = 8,
                minute = 30,
                dailyRepeat = true,
                active = true,
                notes = "Sabah",
                authorizedUids = listOf("elder_1", "fam_1")
            )
        )
        store.saveCachedMedications(meds)
        val loadedMeds = store.getCachedMedications()
        assertEquals(1, loadedMeds.size)
        assertEquals("Kalp İlacı", loadedMeds.first().name)
    }

    @Test
    fun `alarm scheduler and boot receiver reschedule active medication alarms`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalCareStore(context)
        store.saveCachedMedications(
            listOf(
                CachedMedicationAlarm(
                    id = "med_boot_1",
                    elderId = "elder_1",
                    name = "Tansiyon",
                    dosage = "1 Tablet",
                    hour = 10,
                    minute = 15,
                    dailyRepeat = true,
                    active = true,
                    notes = "",
                    authorizedUids = listOf("elder_1")
                )
            )
        )

        val receiver = BootCompletedReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        // Allow async goAsync coroutine on Dispatchers.IO a moment to finish scheduling
        Thread.sleep(300)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = shadowOf(alarmManager)
        assertTrue("Expected scheduled alarms after boot", shadowAlarm.scheduledAlarms.isNotEmpty())

        MedicationAlarmScheduler(context).cancelMedication("med_boot_1")
    }

    @Test
    fun `role onboarding screen validates name and switches role selection`() {
        var confirmedRole: UserRole? = null
        var confirmedName = ""

        composeRule.setContent {
            GuvenliAdimTheme {
                RoleOnboardingScreen(
                    initialName = "",
                    email = "ayse@example.com",
                    isBusy = false,
                    onConfirmRole = { name, role, _ ->
                        confirmedName = name
                        confirmedRole = role
                    },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("confirm_role_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("onboarding_name_input").performTextInput("Ayşe Teyze")
        composeRule.onNodeWithTag("role_family_card").performClick()
        composeRule.onNodeWithTag("confirm_role_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("Ayşe Teyze", confirmedName)
        assertEquals(UserRole.FAMILY, confirmedRole)
    }

    @Test
    fun `elderly home screen shows check-in banner and confirms im okay`() {
        var okayClicked = false
        val profile = UserProfile(
            id = "e1",
            userId = "e1",
            displayName = "Hasan Bey",
            role = UserRole.ELDERLY.name,
            pairingCode = "A1B2C3",
            monitoringEnabled = true
        )

        composeRule.setContent {
            GuvenliAdimTheme {
                HomeScreen(
                    profile = profile,
                    linkedElderProfile = null,
                    mobilityStatus = MobilityStatus(
                        elderId = "e1",
                        monitoringActive = true,
                        state = MobilityState.CHECK_IN_SENT.name,
                        lastMotionEpochMs = System.currentTimeMillis() - 1800_000L
                    ),
                    liveTelemetry = LiveSensorTelemetry(
                        serviceRunning = true,
                        state = MobilityState.CHECK_IN_SENT,
                        lastMotionEpochMs = System.currentTimeMillis() - 1800_000L
                    ),
                    medications = emptyList(),
                    medicationLogs = emptyList(),
                    events = emptyList(),
                    caregivers = emptyList(),
                    isOnline = true,
                    onStartMonitoring = {},
                    onStopMonitoring = {},
                    onConfirmOkay = { okayClicked = true },
                    onMarkMedicationTaken = {},
                    onNavigateToMedications = {},
                    onNavigateToEvents = {},
                    onNavigateToFamily = {},
                    onNavigateToSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("im_okay_button").assertIsDisplayed().performClick()
        assertTrue(okayClicked)
    }

    @Test
    fun `medications screen allows adding and marking medication as taken`() {
        var addedName = ""
        var takenMedId = ""
        val profile = UserProfile(id = "e1", userId = "e1", displayName = "Ayşe", role = UserRole.ELDERLY.name)
        val med = Medication(
            id = "m1",
            elderId = "e1",
            name = "Şeker İlacı",
            dosage = "1 Tablet",
            hour = 9,
            minute = 0,
            dailyRepeat = true,
            active = true
        )

        composeRule.setContent {
            GuvenliAdimTheme {
                MedicationsScreen(
                    profile = profile,
                    medications = listOf(med),
                    medicationLogs = listOf(
                        MedicationLog(
                            id = "m_old",
                            elderId = "e1",
                            medicationId = "m_old",
                            medicationName = "D Vitamini",
                            scheduledHour = 8,
                            scheduledMinute = 0,
                            scheduledDateKey = CareRepository.todayDateKey(),
                            status = MedicationLogStatus.MISSED.name
                        )
                    ),
                    onAddMedication = { name, _, _, _, _, _ -> addedName = name },
                    onToggleMedicationActive = { _, _ -> },
                    onDeleteMedication = {},
                    onMarkTaken = { takenMedId = it.id }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("took_med_button_m1").performClick()
        assertEquals("m1", takenMedId)

        composeRule.onNodeWithTag("add_medication_fab").performClick()
        composeRule.onNodeWithTag("med_name_input").performTextInput("Aspirin")
        composeRule.onNodeWithTag("save_medication_button").performClick()
        assertEquals("Aspirin", addedName)
    }

    @Test
    fun `family screen requires 6-char pairing code and submits pairing`() {
        var submittedCode = ""
        val familyProfile = UserProfile(
            id = "f1",
            userId = "f1",
            displayName = "Mehmet",
            role = UserRole.FAMILY.name
        )

        composeRule.setContent {
            GuvenliAdimTheme {
                FamilyScreen(
                    profile = familyProfile,
                    linkedElderProfile = null,
                    linkedElderStatus = null,
                    caregivers = emptyList(),
                    isBusy = false,
                    onRegenerateCode = {},
                    onPairWithCode = { code, _ -> submittedCode = code },
                    onRemoveCaregiver = {},
                    onUnpairSelf = {}
                )
            }
        }

        composeRule.onNodeWithTag("pair_submit_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("pair_code_input").performTextInput("k7m9p2")
        composeRule.onNodeWithTag("pair_submit_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("K7M9P2", submittedCode)
    }
}
