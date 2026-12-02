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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function buildSampleMonths() {
  const names = [
    "APRIL", "MAY", "JUNE", "JULY", "AUGUST", "SEPTEMBER",
    "OCTOBER", "NOVEMBER", "DECEMBER", "JANUARY", "FEBRUARY", "MARCH"
  ];
  return names.map((monthName, idx) => ({
    sr: idx + 1,
    monthName,
    targetLakh: 5.0,
    collectionLakh: 2.5,
  }));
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write user profiles or targetSheets", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("targetSheets").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_1").set({
      userId: ALICE_UID,
      docRef: "BW/TS/2026-27",
      officerName: "Pravin Kumar Waghmare",
      centerHq: "Tasgaon",
      yearLabel: "2026-27",
      lySaleLakh: 10.0,
      targetLakh: 60.0,
      lyOutstdLakh: 5.0,
      lyCollLakh: 2.0,
      currOutstdLakh: 3.0,
      collTargetPercent: 50.0,
      months: buildSampleMonths(),
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create, read, update, and delete own profile and targetSheet", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Pravin Kumar Waghmare",
      role: "Asm",
      employeeCode: "BW-ASM-01",
      darkMode: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Pravin Waghmare",
      role: "Rsm",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_2026").set({
      userId: ALICE_UID,
      docRef: "BW/TS/2026-27",
      officerName: "Pravin Kumar Waghmare",
      centerHq: "Tasgaon Kadegaon Khanapur",
      yearLabel: "2026-27",
      lySaleLakh: 10.0,
      targetLakh: 60.0,
      lyOutstdLakh: 5.0,
      lyCollLakh: 2.0,
      currOutstdLakh: 3.0,
      collTargetPercent: 50.0,
      months: buildSampleMonths(),
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_2026").update({
      centerHq: "Tasgaon Khanapur",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_2026").delete()
  );
});

test("Cross-user access, ghost fields, immutable createdAt edits, and invalid month counts are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_1").set({
      userId: ALICE_UID,
      docRef: "BW/TS/2026-27",
      officerName: "Pravin Kumar Waghmare",
      centerHq: "Tasgaon",
      yearLabel: "2026-27",
      lySaleLakh: 10.0,
      targetLakh: 60.0,
      lyOutstdLakh: 5.0,
      lyCollLakh: 2.0,
      currOutstdLakh: 3.0,
      collTargetPercent: 50.0,
      months: buildSampleMonths(),
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("targetSheets").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_1").update({
      officerName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Ghost @DocumentId `id` field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_2").set({
      id: "sheet_2",
      userId: ALICE_UID,
      docRef: "BW/TS/2026-27",
      officerName: "Pravin Kumar Waghmare",
      centerHq: "Tasgaon",
      yearLabel: "2026-27",
      lySaleLakh: 10.0,
      targetLakh: 60.0,
      lyOutstdLakh: 5.0,
      lyCollLakh: 2.0,
      currOutstdLakh: 3.0,
      collTargetPercent: 50.0,
      months: buildSampleMonths(),
      createdAt: created,
      updatedAt: created,
    })
  );

  // Wrong months array size rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_3").set({
      userId: ALICE_UID,
      docRef: "BW/TS/2026-27",
      officerName: "Pravin Kumar Waghmare",
      centerHq: "Tasgaon",
      yearLabel: "2026-27",
      lySaleLakh: 10.0,
      targetLakh: 60.0,
      lyOutstdLakh: 5.0,
      lyCollLakh: 2.0,
      currOutstdLakh: 3.0,
      collTargetPercent: 50.0,
      months: [],
      createdAt: created,
      updatedAt: created,
    })
  );
});
