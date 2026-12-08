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
const ADMIN_UID = "owner_admin_001";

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("sync_dealer_forms").get());
  await assertFails(unauthDb.collection("price_list_items").get());
  await assertFails(unauthDb.collection("outstanding_items").get());
  await assertFails(unauthDb.collection("sync_conflicts").get());
  await assertFails(unauthDb.collection("app_config").doc("owner_vault").get());
  await assertFails(unauthDb.collection("cloud_backup_snapshots").get());
});

test("Legacy user profile & targetSheets rules remain enforced", async () => {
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
    aliceDb.collection("users").doc(ALICE_UID).collection("targetSheets").doc("sheet_2026").set({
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
});

test("Assigned employee email allows multi-device recovery while blocking other users & spoofing", async () => {
  const created = new Date(Date.now() - 5000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "vionex9087@gmail.com",
    email_verified: true,
  }).firestore();
  const aliceVerifiedDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@blackworm.in",
    email_verified: true,
  }).firestore();
  const aliceUnverifiedDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@blackworm.in",
    email_verified: false,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@blackworm.in",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    adminDb.collection("sync_user_forms").doc("emp_alice").set({
      ownerUid: ADMIN_UID,
      appUserId: "emp_alice",
      assignedEmail: "alice@blackworm.in",
      recordTitle: "Alice Officer",
      updatedByName: "Owner Admin",
      clientUpdatedAtMillis: Date.now() - 3000,
      deleted: false,
      payloadJson: "{\"fullName\":\"Alice Officer\"}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice with verified email pulls her own record created by Admin on a new device
  await assertSucceeds(
    aliceVerifiedDb.collection("sync_user_forms").where("assignedEmail", "==", "alice@blackworm.in").get()
  );

  // Spoofed unverified email must FAIL
  await assertFails(
    aliceUnverifiedDb.collection("sync_user_forms").where("assignedEmail", "==", "alice@blackworm.in").get()
  );

  // Bob cannot read or hijack Alice's assignedEmail
  await assertFails(bobDb.collection("sync_user_forms").doc("emp_alice").get());
  await assertFails(
    aliceVerifiedDb.collection("sync_user_forms").doc("emp_alice").update({
      assignedEmail: "bob@blackworm.in",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin-only app_config/owner_vault & cloud_backup_snapshots block non-admin access", async () => {
  const created = new Date(Date.now() - 5000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "vionex9087@gmail.com",
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@blackworm.in",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    adminDb.collection("app_config").doc("owner_vault").set({
      configType: "OWNER_VAULT",
      ownerUid: ADMIN_UID,
      ownerFullName: "Pravin Kumar Waghmare",
      ownerLoginId: "owner",
      ownerPasswordHash: "sha256$salt$hashvalue123",
      ownerRole: "Owner",
      autoBackupEnabled: true,
      updatedByName: "Owner",
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    adminDb.collection("app_config").doc("company_branding").set({
      configType: "BRANDING",
      companyName: "BLACKWORM AGRITECH PVT LTD",
      logoBase64: "iVBORw0KGgo=",
      updatedByName: "Owner",
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Non-admin can read branding logo, CANNOT read owner_vault or write branding
  await assertSucceeds(aliceDb.collection("app_config").doc("company_branding").get());
  await assertFails(aliceDb.collection("app_config").doc("owner_vault").get());
  await assertFails(
    aliceDb.collection("app_config").doc("company_branding").update({
      companyName: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cloud backup snapshots: Admin only
  await assertSucceeds(
    adminDb.collection("cloud_backup_snapshots").doc("snap_1").set({
      ownerUid: ADMIN_UID,
      compressionAlgo: "GZIP_BASE64",
      sha256Checksum: "0123456789abcdef0123456789abcdef",
      rawBytes: 12000,
      compressedBytes: 2400,
      recordCount: 15,
      summaryLabel: "15 records (80% saved)",
      createdByName: "Owner",
      clientUpdatedAtMillis: Date.now() - 2000,
      compressedPayloadBase64: "H4sIAAAAAAAAAwMAAAAAAAAAAAA=",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(aliceDb.collection("cloud_backup_snapshots").get());
  await assertFails(aliceDb.collection("cloud_backup_snapshots").doc("snap_1").get());
});

test("Team notices enforce Admin broadcast/targeted read access and block non-admin spoofing", async () => {
  const created = new Date(Date.now() - 5000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "vionex9087@gmail.com",
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@blackworm.in",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@blackworm.in",
    email_verified: true,
  }).firestore();

  // Admin creates broadcast ALL notice and USER-specific notice for Alice
  await assertSucceeds(
    adminDb.collection("team_notices").doc("notice_all_1").set({
      ownerUid: ADMIN_UID,
      recipientScope: "ALL",
      targetUserId: "",
      targetOfficerName: "All Employees",
      title: "Monthly Meeting",
      message: "Submit traveling sheet before 5 PM.",
      moduleName: "Admin Notice",
      actorName: "Owner",
      actorRole: "Owner",
      actorIsAdmin: true,
      clientCreatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    adminDb.collection("team_notices").doc("notice_alice_1").set({
      ownerUid: ADMIN_UID,
      recipientScope: "USER",
      assignedEmail: "alice@blackworm.in",
      targetUserId: "emp_alice",
      targetOfficerName: "Alice Officer",
      title: "Target Updated",
      message: "Updated target for Sangli region.",
      moduleName: "Target Sheet",
      actorName: "Owner",
      actorRole: "Owner",
      actorIsAdmin: true,
      clientCreatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice reads both ALL and her USER notice; Bob reads ALL but NOT Alice's notice
  await assertSucceeds(aliceDb.collection("team_notices").doc("notice_all_1").get());
  await assertSucceeds(aliceDb.collection("team_notices").doc("notice_alice_1").get());
  await assertSucceeds(bobDb.collection("team_notices").doc("notice_all_1").get());
  await assertFails(bobDb.collection("team_notices").doc("notice_alice_1").get());

  // Employee cannot send fake ALL broadcast or spoof actorIsAdmin
  await assertFails(
    aliceDb.collection("team_notices").doc("notice_fake_all").set({
      ownerUid: ALICE_UID,
      recipientScope: "ALL",
      targetUserId: "",
      targetOfficerName: "",
      title: "Fake Broadcast",
      message: "Blocked",
      moduleName: "Admin Notice",
      actorName: "Alice",
      actorRole: "Officer",
      actorIsAdmin: false,
      clientCreatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Employee can send ADMIN activity notification for their submitted form
  await assertSucceeds(
    aliceDb.collection("team_notices").doc("notice_emp_activity").set({
      ownerUid: ALICE_UID,
      recipientScope: "ADMIN",
      targetUserId: "emp_alice",
      targetOfficerName: "Alice Officer",
      title: "Alice updated Dealer Form",
      message: "Dealer #105 added.",
      moduleName: "Dealer Management",
      actorName: "Alice Officer",
      actorRole: "Field Officer",
      actorIsAdmin: false,
      clientCreatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(adminDb.collection("team_notices").doc("notice_emp_activity").get());
});

