const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ELDER_UID = "elder_ayse_123";
const FAMILY_UID = "family_mehmet_456";
const STRANGER_UID = "stranger_eve_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function buildElderProfile(ts) {
  return {
    userId: ELDER_UID,
    displayName: "Ayşe Teyze",
    email: "ayse@example.com",
    role: "ELDERLY",
    pairingCode: "K7M9P2",
    caregiverUids: [],
    inactivityThresholdMinutes: 30,
    responseTimeoutSeconds: 60,
    sensitivityLevel: "MEDIUM",
    monitoringEnabled: true,
    highContrastMode: false,
    largeTextMode: true,
    darkThemeMode: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users are denied everywhere", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ELDER_UID).get());
  await assertFails(unauthDb.collection("pairing_codes").doc("K7M9P2").get());
  await assertFails(unauthDb.collection("users").doc(ELDER_UID).set(buildElderProfile(new Date(Date.now() - 1000))));
});

test("User profile create, partial update, and cross-user isolation", async () => {
  const elderDb = testEnv.authenticatedContext(ELDER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(elderDb.collection("users").doc(ELDER_UID).set(buildElderProfile(ts)));

  // Reject ghost field (shadow update test)
  await assertFails(
    elderDb.collection("users").doc(ELDER_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    elderDb.collection("users").doc(ELDER_UID).update({
      monitoringEnabled: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    elderDb.collection("users").doc(ELDER_UID).update({
      inactivityThresholdMinutes: 45,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Stranger cannot read or list users
  await assertFails(strangerDb.collection("users").doc(ELDER_UID).get());
  await assertFails(strangerDb.collection("users").get());
});

test("Secure pairing code flow and caregiver authorization", async () => {
  const elderDb = testEnv.authenticatedContext(ELDER_UID).firestore();
  const familyDb = testEnv.authenticatedContext(FAMILY_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(elderDb.collection("users").doc(ELDER_UID).set(buildElderProfile(ts)));
  await assertSucceeds(
    elderDb.collection("pairing_codes").doc("K7M9P2").set({
      code: "K7M9P2",
      elderId: ELDER_UID,
      elderName: "Ayşe Teyze",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Listing pairing_codes must fail (anti-scraping)
  await assertFails(familyDb.collection("pairing_codes").get());

  // Family can look up exact 6-char pairing code
  await assertSucceeds(familyDb.collection("pairing_codes").doc("K7M9P2").get());

  // Stranger cannot link with wrong code
  await assertFails(
    strangerDb.collection("users").doc(ELDER_UID).collection("caregivers").doc(STRANGER_UID).set({
      elderId: ELDER_UID,
      familyUid: STRANGER_UID,
      familyName: "Stranger",
      familyEmail: "s@example.com",
      relationLabel: "Unknown",
      pairingCode: "WRONG1",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Family links with valid pairing code
  await assertSucceeds(
    familyDb.collection("users").doc(ELDER_UID).collection("caregivers").doc(FAMILY_UID).set({
      elderId: ELDER_UID,
      familyUid: FAMILY_UID,
      familyName: "Mehmet Yılmaz",
      familyEmail: "mehmet@example.com",
      relationLabel: "Oğlu",
      pairingCode: "K7M9P2",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Paired family can now read elder's profile, stranger still denied
  await assertSucceeds(familyDb.collection("users").doc(ELDER_UID).get());
  await assertFails(strangerDb.collection("users").doc(ELDER_UID).get());
});

test("Medications, logs, and mobility events enforce ownership and paired family access", async () => {
  const elderDb = testEnv.authenticatedContext(ELDER_UID).firestore();
  const familyDb = testEnv.authenticatedContext(FAMILY_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(elderDb.collection("users").doc(ELDER_UID).set(buildElderProfile(ts)));
  await assertSucceeds(
    elderDb.collection("pairing_codes").doc("K7M9P2").set({
      code: "K7M9P2",
      elderId: ELDER_UID,
      elderName: "Ayşe Teyze",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    familyDb.collection("users").doc(ELDER_UID).collection("caregivers").doc(FAMILY_UID).set({
      elderId: ELDER_UID,
      familyUid: FAMILY_UID,
      familyName: "Mehmet Yılmaz",
      familyEmail: "mehmet@example.com",
      relationLabel: "Oğlu",
      pairingCode: "K7M9P2",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Elder adds medication with authorizedUids (NO 'id' field)
  await assertSucceeds(
    elderDb.collection("users").doc(ELDER_UID).collection("medications").doc("med_1").set({
      elderId: ELDER_UID,
      name: "Tansiyon İlacı",
      dosage: "1 Tablet",
      hour: 9,
      minute: 0,
      dailyRepeat: true,
      active: true,
      notes: "Kahvaltıdan sonra",
      authorizedUids: [ELDER_UID, FAMILY_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject 'id' field injection on create
  await assertFails(
    elderDb.collection("users").doc(ELDER_UID).collection("medications").doc("med_2").set({
      id: "med_2",
      elderId: ELDER_UID,
      name: "Vitamin D",
      dosage: "1 Damla",
      hour: 12,
      minute: 0,
      dailyRepeat: true,
      active: true,
      notes: "",
      authorizedUids: [ELDER_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Elder adds another medication without FAMILY_UID yet to prove rules are not filters
  await assertSucceeds(
    elderDb.collection("users").doc(ELDER_UID).collection("medications").doc("med_private").set({
      elderId: ELDER_UID,
      name: "Gece İlacı",
      dosage: "1 Tablet",
      hour: 22,
      minute: 0,
      dailyRepeat: true,
      active: true,
      notes: "",
      authorizedUids: [ELDER_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Family queries medications using array-contains filter matching rule -> succeeds
  await assertSucceeds(
    familyDb.collection("users").doc(ELDER_UID).collection("medications")
      .where("authorizedUids", "array-contains", FAMILY_UID)
      .get()
  );

  // Unfiltered family list query fails (because rules are not filters)
  await assertFails(familyDb.collection("users").doc(ELDER_UID).collection("medications").get());

  // Stranger unfiltered or elder-targeted query fails
  await assertFails(strangerDb.collection("users").doc(ELDER_UID).collection("medications").get());
  await assertFails(
    strangerDb.collection("users").doc(ELDER_UID).collection("medications")
      .where("authorizedUids", "array-contains", ELDER_UID)
      .get()
  );
  // Stranger self-filtered query returns 0 documents (cannot see elder's meds)
  const strangerSelfSnap = await assertSucceeds(
    strangerDb.collection("users").doc(ELDER_UID).collection("medications")
      .where("authorizedUids", "array-contains", STRANGER_UID)
      .get()
  );
  if (!strangerSelfSnap.empty) {
    throw new Error("Stranger must not receive any medication documents");
  }

  // Elder updates live mobility status; family can read it, stranger cannot
  await assertSucceeds(
    elderDb.collection("users").doc(ELDER_UID).collection("status").doc("mobility").set({
      elderId: ELDER_UID,
      monitoringActive: true,
      state: "ACTIVE",
      lastMotionEpochMs: Date.now() - 1000,
      lastMagnitudeDelta: 0.42,
      authorizedUids: [ELDER_UID, FAMILY_UID],
      updatedAt: ts,
    })
  );
  await assertSucceeds(familyDb.collection("users").doc(ELDER_UID).collection("status").doc("mobility").get());
  await assertFails(strangerDb.collection("users").doc(ELDER_UID).collection("status").doc("mobility").get());

  // Elder logs a taken medication dose; family reads via array-contains
  await assertSucceeds(
    elderDb.collection("users").doc(ELDER_UID).collection("medication_logs").doc("log_1").set({
      elderId: ELDER_UID,
      medicationId: "med_1",
      medicationName: "Tansiyon İlacı",
      scheduledHour: 9,
      scheduledMinute: 0,
      scheduledDateKey: "2026-12-17",
      status: "TAKEN",
      takenAtEpochMs: Date.now() - 500,
      authorizedUids: [ELDER_UID, FAMILY_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    familyDb.collection("users").doc(ELDER_UID).collection("medication_logs")
      .where("authorizedUids", "array-contains", FAMILY_UID)
      .get()
  );

  // Elder creates mobility alert event; family acknowledges it
  await assertSucceeds(
    elderDb.collection("users").doc(ELDER_UID).collection("mobility_events").doc("evt_1").set({
      elderId: ELDER_UID,
      elderName: "Ayşe Teyze",
      eventType: "FAMILY_ALERT_INACTIVITY",
      severity: "ALERT",
      title: "Hareketsizlik Uyarısı",
      message: "30 dakikadır hareket algılanmadı ve kontrol bildirimi yanıtlanmadı.",
      acknowledgedByFamily: false,
      eventEpochMs: Date.now() - 2000,
      authorizedUids: [ELDER_UID, FAMILY_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    familyDb.collection("users").doc(ELDER_UID).collection("mobility_events").doc("evt_1").update({
      acknowledgedByFamily: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Family cannot tamper with event message or delete elder's event
  await assertFails(
    familyDb.collection("users").doc(ELDER_UID).collection("mobility_events").doc("evt_1").update({
      message: "Tampered",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    familyDb.collection("users").doc(ELDER_UID).collection("mobility_events").doc("evt_1").delete()
  );
});
