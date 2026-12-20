const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user denied on all FocusSync collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("devices").get()
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("policies").get()
  );
});

test("Owner can manage profile, devices, policies, and shared quotas", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ali",
      email: "ali@example.com",
      offlinePolicy: "STRICT",
      language: "FA",
      themeMode: "SYSTEM",
      reduceMotion: false,
      blurEnabled: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("devices")
      .doc("dev_1")
      .set({
        deviceName: "Pixel 9 Pro",
        model: "Pixel 9 Pro",
        platform: "ANDROID",
        appVersion: "2.0.0",
        role: "PRIMARY",
        status: "ONLINE",
        todayUsageMinutes: 42,
        policyVersion: 3,
        locked: false,
        lastSeenAt: past,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Reject ghost field on policy create
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("policies")
      .doc("pol_bad")
      .set({
        id: "pol_bad",
        packageId: "com.google.android.youtube",
        appLabel: "YouTube",
        category: "VIDEO",
        listType: "LIMITED",
        dailyLimitMinutes: 45,
        weeklyLimitMinutes: 300,
        sharedQuota: true,
        targetDeviceIds: [],
        maxLaunchesPerDay: 10,
        minCooldownMinutes: 5,
        breakIntervalMinutes: 30,
        breakDurationMinutes: 5,
        scheduleStartMin: 0,
        scheduleEndMin: 1439,
        scheduleDaysMask: 127,
        holidayExempt: false,
        strictLocked: false,
        enabled: true,
        version: 1,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Valid policy create & partial update
  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("policies")
      .doc("pol_yt")
      .set({
        packageId: "com.google.android.youtube",
        appLabel: "YouTube",
        category: "VIDEO",
        listType: "LIMITED",
        dailyLimitMinutes: 45,
        weeklyLimitMinutes: 300,
        sharedQuota: true,
        targetDeviceIds: [],
        maxLaunchesPerDay: 10,
        minCooldownMinutes: 5,
        breakIntervalMinutes: 30,
        breakDurationMinutes: 5,
        scheduleStartMin: 0,
        scheduleEndMin: 1439,
        scheduleDaysMask: 127,
        holidayExempt: false,
        strictLocked: false,
        enabled: true,
        version: 1,
        createdAt: past,
        updatedAt: past,
      })
  );

  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("policies")
      .doc("pol_yt")
      .update({
        dailyLimitMinutes: 30,
        version: 2,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Shared quota create & update
  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("sharedQuotas")
      .doc("2026-12-19_com.google.android.youtube")
      .set({
        dateKey: "2026-12-19",
        packageId: "com.google.android.youtube",
        consumedMinutes: 35,
        consumedLaunches: 4,
        deviceUsageMap: { dev_1: 15, dev_2: 20 },
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("Cross-user access blocked and append-only events immutable", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("usageEvents")
      .doc("evt_1")
      .set({
        sessionId: "sess_1",
        idempotencyKey: "key_1",
        deviceId: "dev_1",
        packageId: "com.google.android.youtube",
        dateKey: "2026-12-19",
        durationSeconds: 600,
        monotonicElapsedMs: 600000,
        launchCount: 1,
        hourOfDay: 14,
        createdAt: past,
      })
  );

  // Append-only: update must fail
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("usageEvents")
      .doc("evt_1")
      .update({ durationSeconds: 1 })
  );

  // Cross-user read/write must fail
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("usageEvents").get()
  );
  await assertFails(
    bob
      .collection("users")
      .doc(ALICE_UID)
      .collection("usageEvents")
      .doc("evt_1")
      .get()
  );

  // Future timestamp must fail
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("tamperEvents")
      .doc("tmp_future")
      .set({
        eventType: "CLOCK_DRIFT",
        deviceId: "dev_1",
        detail: "Future clock test",
        severity: "WARNING",
        createdAt: new Date(Date.now() + 60000),
      })
  );
});

test("Focus session terminal state lock prevents modifying completed session", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("focusSessions")
      .doc("focus_1")
      .set({
        title: "Deep Work",
        durationMinutes: 90,
        remainingSeconds: 0,
        status: "COMPLETED",
        blockedPackages: ["com.google.android.youtube"],
        allowedEssentials: [],
        strictMode: true,
        crossDevice: true,
        participatingDeviceIds: ["dev_1"],
        startedAtEpochMs: Date.now() - 5400000,
        endsAtEpochMs: Date.now() - 5000,
        createdAt: past,
        updatedAt: past,
      })
  );

  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("focusSessions")
      .doc("focus_1")
      .update({
        status: "ACTIVE",
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});
