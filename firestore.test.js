const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_01";
const BOB = "bob_uid_02";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function googleAuth(uid) {
  return testEnv.authenticatedContext(uid, {
    firebase: { sign_in_provider: "google.com" },
    email: `${uid}@gmail.com`,
    email_verified: true,
  });
}

function otpVerifiedAuth(uid) {
  return testEnv.authenticatedContext(uid, {
    firebase: { sign_in_provider: "custom" },
    email_otp_verified: true,
    email: `${uid}@gmail.com`,
  });
}

function unverifiedEmailAuth(uid) {
  return testEnv.authenticatedContext(uid, {
    firebase: { sign_in_provider: "password" },
    email: `${uid}@gmail.com`,
    email_verified: false,
  });
}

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

test("Unauthenticated and unverified email users are blocked", async () => {
  const now = new Date(Date.now() - 1000);
  const profile = {
    userId: ALICE,
    displayName: "Alice",
    languageCode: "en",
    themeMode: "DARK",
    onboardingCompleted: true,
    termuxOnboardingCompleted: false,
    createdAt: now,
    updatedAt: now,
  };
  await assertFails(testEnv.unauthenticatedContext().firestore().doc(`users/${ALICE}`).set(profile));
  await assertFails(unverifiedEmailAuth(ALICE).firestore().doc(`users/${ALICE}`).set(profile));
});

test("Server-only OTP challenge collections reject all client access", async () => {
  const db = googleAuth(ALICE).firestore();
  await assertFails(db.doc("server_auth_challenges/ch_1").get());
  await assertFails(db.doc("server_auth_challenges/ch_1").set({ code: "123456" }));
  await assertFails(db.doc("server_rate_limits/ip_1").get());
});

test("Verified Google and OTP users manage only their own profile", async () => {
  const now = new Date(Date.now() - 2000);
  const aliceDb = googleAuth(ALICE).firestore();
  const bobDb = otpVerifiedAuth(BOB).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}`).set({
      userId: ALICE,
      email: "alice@gmail.com",
      displayName: "Alice",
      languageCode: "vi",
      themeMode: "DARK",
      onboardingCompleted: true,
      termuxOnboardingCompleted: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}`).update({
      languageCode: "ar",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject cross-user read/write
  await assertFails(bobDb.doc(`users/${ALICE}`).get());
  await assertFails(bobDb.doc(`users/${ALICE}`).update({ displayName: "Hacked", updatedAt: now }));
  // Reject shadow field
  await assertFails(
    aliceDb.doc(`users/${ALICE}`).update({ isAdmin: true, updatedAt: new Date(Date.now() - 500) })
  );
  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE}`).update({ displayName: "Future", updatedAt: new Date(Date.now() + 60000) })
  );
});

test("Server metadata enforces fencing-token monotonicity and rejects decreasing tokens", async () => {
  const now = new Date(Date.now() - 3000);
  const aliceDb = googleAuth(ALICE).firestore();
  const serverRef = aliceDb.doc(`users/${ALICE}/servers/srv_main`);

  await assertSucceeds(
    serverRef.set({
      userId: ALICE,
      name: "Survival Moon",
      directoryName: "survival_moon",
      software: "PAPER",
      minecraftVersion: "1.21.4",
      ramMb: 2048,
      serverPort: 25565,
      ownerDeviceId: "dev_1",
      lastKnownStatus: "STOPPED",
      lockFencingToken: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Incrementing fencing token succeeds
  await assertSucceeds(
    serverRef.update({
      lockFencingToken: 2,
      lockOwnerDeviceId: "dev_1",
      lockOperation: "BACKUP",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Decreasing fencing token fails
  await assertFails(
    serverRef.update({
      lockFencingToken: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject listing another user's servers
  await assertFails(otpVerifiedAuth(BOB).firestore().collection(`users/${ALICE}/servers`).get());
  // Owner listing succeeds
  await assertSucceeds(aliceDb.collection(`users/${ALICE}/servers`).get());
});

test("Backup metadata enforces owner isolation and valid TERMUX storage location", async () => {
  const now = new Date(Date.now() - 2000);
  const aliceDb = googleAuth(ALICE).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}/backups/bkp_1`).set({
      userId: ALICE,
      serverId: "srv_main",
      archiveName: "survival_20261231.tar.gz",
      sizeBytes: 102400,
      scheduleType: "HOURS_24",
      status: "COMPLETE",
      pinned: false,
      storageLocation: "TERMUX",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.doc(`users/${ALICE}/backups/bkp_2`).set({
      userId: ALICE,
      serverId: "srv_main",
      archiveName: "bad.tar.gz",
      sizeBytes: 100,
      scheduleType: "MANUAL",
      status: "COMPLETE",
      pinned: false,
      storageLocation: "CLOUD",
      createdAt: now,
      updatedAt: now,
    })
  );
});
