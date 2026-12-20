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

test("company_accounts enforces multi-company isolation, member reads, and owner delete", async () => {
  const created = new Date(Date.now() - 5000);
  const ownerADb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admina@companya.com",
    email_verified: true,
  }).firestore();
  const ownerBDb = testEnv.authenticatedContext(BOB_UID, {
    email: "adminb@companyb.com",
    email_verified: true,
  }).firestore();
  const aliceMemberDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@companya.com",
    email_verified: true,
  }).firestore();
  const aliceUnverifiedDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@companya.com",
    email_verified: false,
  }).firestore();

  await assertSucceeds(
    ownerADb.collection("company_accounts").doc("BW-COMPA1").set({
      companyId: "BW-COMPA1",
      ownerUid: ADMIN_UID,
      ownerEmail: "admina@companya.com",
      ownerFullName: "Rajesh Kulkarni",
      ownerMobile: "9876543210",
      ownerDob: "01/01/1985",
      ownerLoginId: "rajesh_owner",
      ownerPasswordHash: "sha256$salt123$hashabc123",
      ownerSealedPassword: "sealed_value_abc",
      ownerRole: "Owner",
      companyName: "COMPANY A AGRI PVT LTD",
      tagline: "QUALITY SEEDS",
      cinNumber: "U01110MH2020PTC111111",
      gstNumber: "27AAAAA0000A1Z5",
      address: "Sangli, Maharashtra",
      companyEmail: "info@companya.com",
      companyMobile: "9876543210",
      customerCareNumber: "1800123456",
      logoBase64: "",
      memberEmails: ["alice@companya.com"],
      autoBackupEnabled: true,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ownerBDb.collection("company_accounts").doc("BW-COMPB1").set({
      companyId: "BW-COMPB1",
      ownerUid: BOB_UID,
      ownerEmail: "adminb@companyb.com",
      ownerFullName: "Vikram Joshi",
      ownerMobile: "9123456789",
      ownerDob: "15/05/1982",
      ownerLoginId: "vikram_owner",
      ownerPasswordHash: "sha256$salt999$hashxyz999",
      ownerSealedPassword: "sealed_value_xyz",
      ownerRole: "Owner",
      companyName: "COMPANY B SEEDS LTD",
      tagline: "",
      cinNumber: "",
      gstNumber: "",
      address: "Pune, Maharashtra",
      companyEmail: "info@companyb.com",
      companyMobile: "9123456789",
      customerCareNumber: "",
      logoBase64: "",
      memberEmails: [],
      autoBackupEnabled: true,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Company A owner updates Company A, blocked from reading/modifying/deleting Company B
  await assertSucceeds(
    ownerADb.collection("company_accounts").doc("BW-COMPA1").update({
      companyName: "COMPANY A AGRITECH UPDATED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(ownerADb.collection("company_accounts").doc("BW-COMPB1").get());
  await assertFails(ownerADb.collection("company_accounts").doc("BW-COMPB1").delete());

  // Verified Company A member can read & query Company A only, cannot update or delete
  await assertSucceeds(aliceMemberDb.collection("company_accounts").doc("BW-COMPA1").get());
  await assertSucceeds(
    aliceMemberDb.collection("company_accounts")
      .where("memberEmails", "array-contains", "alice@companya.com")
      .get()
  );
  await assertFails(aliceUnverifiedDb.collection("company_accounts").doc("BW-COMPA1").get());
  await assertFails(
    aliceMemberDb.collection("company_accounts").doc("BW-COMPA1").update({
      companyName: "Tampered",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(aliceMemberDb.collection("company_accounts").doc("BW-COMPA1").delete());

  // Company-scoped records & team queries
  await assertSucceeds(
    ownerADb.collection("price_list_items").doc("price_a1").set({
      ownerUid: ADMIN_UID,
      companyId: "BW-COMPA1",
      appUserId: "",
      sharedWithTeam: true,
      productName: "Blackworm Gold",
      packSize: "500ml",
      mrp: 650,
      dealerRate: 500,
      gstPercent: 18,
      category: "Bio",
      notes: "Standard",
      updatedByName: "Rajesh Kulkarni",
      clientUpdatedAtMillis: Date.now() - 1000,
      deleted: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ownerADb.collection("team_notices").doc("notice_compa_all").set({
      ownerUid: ADMIN_UID,
      companyId: "BW-COMPA1",
      recipientScope: "ALL",
      targetUserId: "",
      targetOfficerName: "All Employees",
      title: "Team Update",
      message: "Price list updated",
      moduleName: "Admin Notice",
      actorName: "Rajesh Kulkarni",
      actorRole: "Owner",
      actorIsAdmin: true,
      clientCreatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Company A member queries matching Kotlin listener queries succeed; Company B fails
  await assertSucceeds(
    aliceMemberDb.collection("price_list_items")
      .where("companyId", "==", "BW-COMPA1")
      .where("sharedWithTeam", "==", true)
      .where("deleted", "==", false)
      .get()
  );
  await assertSucceeds(
    aliceMemberDb.collection("team_notices")
      .where("companyId", "==", "BW-COMPA1")
      .where("recipientScope", "==", "ALL")
      .get()
  );
  await assertFails(ownerBDb.collection("price_list_items").doc("price_a1").get());
  await assertFails(ownerBDb.collection("team_notices").doc("notice_compa_all").get());

  // Permanent Admin delete cleanup succeeds for Owner A on Company A docs + company_accounts doc
  await assertSucceeds(ownerADb.collection("price_list_items").doc("price_a1").delete());
  await assertSucceeds(ownerADb.collection("team_notices").doc("notice_compa_all").delete());
  await assertSucceeds(ownerADb.collection("company_accounts").doc("BW-COMPA1").delete());
});

test("Cross-device cloud_login_index & company_device_links enforce SHA-256 secret proof and revocation", async () => {
  const crypto = require("node:crypto");
  const sha256Hex = (txt) => crypto.createHash("sha256").update(txt, "utf8").digest("hex");
  const created = new Date(Date.now() - 5000);

  const ownerADb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "owner@companyx.com",
    email_verified: true,
  }).firestore();
  const device2StaffDb = testEnv.authenticatedContext("device2_staff_uid", {
    email: "personal.phone@gmail.com",
    email_verified: true,
  }).firestore();
  const device3OwnerDb = testEnv.authenticatedContext("device3_owner_uid", {
    email: "owner.second.phone@gmail.com",
    email_verified: true,
  }).firestore();
  const otherCompanyDb = testEnv.authenticatedContext("other_uid", {
    email: "stranger@other.com",
    email_verified: true,
  }).firestore();

  const companyId = "BW-COMPX1";
  const staffLogin = "bwemp101";
  const staffPass = "bw4829";
  const staffSecret = sha256Hex(`bw_cloud_link_v1|${companyId}|${staffLogin}|${staffPass}`);
  const staffDigest = sha256Hex(staffSecret);

  const ownerLogin = "owner_x";
  const ownerPass = "Owner@9988";
  const ownerSecret = sha256Hex(`bw_cloud_link_v1|${companyId}|${ownerLogin}|${ownerPass}`);
  const ownerDigest = sha256Hex(ownerSecret);

  await assertSucceeds(
    ownerADb.collection("company_accounts").doc(companyId).set({
      companyId,
      ownerUid: ADMIN_UID,
      ownerEmail: "owner@companyx.com",
      ownerFullName: "Pravin Waghmare",
      ownerMobile: "9876543210",
      ownerDob: "01/01/1988",
      ownerLoginId: ownerLogin,
      ownerPasswordHash: "sha256$salt01$hash0123456",
      ownerSealedPassword: "aesgcm$sealed",
      ownerRole: "Owner",
      companyName: "COMPANY X AGRI",
      tagline: "GROWTH",
      cinNumber: "",
      gstNumber: "",
      address: "Sangli",
      companyEmail: "info@companyx.com",
      companyMobile: "9876543210",
      customerCareNumber: "",
      logoBase64: "",
      memberEmails: [],
      autoBackupEnabled: true,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Primary owner publishes staff and owner login index entries
  const empIndexId = `emp_${companyId}_emp_101`;
  const ownerIndexId = `owner_${companyId}`;

  await assertSucceeds(
    ownerADb.collection("cloud_login_index").doc(empIndexId).set({
      indexId: empIndexId,
      companyId,
      companyName: "COMPANY X AGRI",
      ownerUid: ADMIN_UID,
      recordType: "EMPLOYEE",
      appUserId: "emp_101",
      loginIdLower: staffLogin,
      empCodeLower: "bwemp101",
      autoCodeLower: "",
      emailLower: "emp101@companyx.com",
      fullName: "Shridhar Shinde",
      designation: "ASM",
      passwordHash: "sha256$salt02$hash998877",
      accessDigest: staffDigest,
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 1500,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ownerADb.collection("cloud_login_index").doc(ownerIndexId).set({
      indexId: ownerIndexId,
      companyId,
      companyName: "COMPANY X AGRI",
      ownerUid: ADMIN_UID,
      recordType: "OWNER",
      appUserId: "",
      loginIdLower: ownerLogin,
      empCodeLower: "",
      autoCodeLower: "",
      emailLower: "owner@companyx.com",
      fullName: "Pravin Waghmare",
      designation: "Owner",
      passwordHash: "sha256$salt01$hash0123456",
      accessDigest: ownerDigest,
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 1500,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Non-owner cannot forge cloud_login_index or query without limit <= 20
  await assertFails(
    otherCompanyDb.collection("cloud_login_index").doc("fake_idx").set({
      indexId: "fake_idx",
      companyId,
      companyName: "COMPANY X AGRI",
      ownerUid: "other_uid",
      recordType: "OWNER",
      appUserId: "",
      loginIdLower: "hacker",
      empCodeLower: "",
      autoCodeLower: "",
      emailLower: "",
      fullName: "Hacker",
      designation: "Owner",
      passwordHash: "sha256$salt00$hash000000",
      accessDigest: sha256Hex("fake"),
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 1500,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(device2StaffDb.collection("cloud_login_index").get());

  // Device 2 queries bounded login index (limit <= 20)
  await assertSucceeds(
    device2StaffDb.collection("cloud_login_index")
      .where("deleted", "==", false)
      .where("loginIdLower", "==", staffLogin)
      .limit(20)
      .get()
  );

  // Device 2 CANNOT access company_accounts or company data yet
  await assertFails(device2StaffDb.collection("company_accounts").doc(companyId).get());

  // Wrong accessSecret or role escalation on device link MUST fail
  const staffLinkId = `${companyId}_device2_staff_uid`;
  await assertFails(
    device2StaffDb.collection("company_device_links").doc(staffLinkId).set({
      linkId: staffLinkId,
      companyId,
      deviceUid: "device2_staff_uid",
      indexId: empIndexId,
      recordType: "EMPLOYEE",
      appUserId: "emp_101",
      accessSecret: sha256Hex("wrong_password"),
      accessDigestSnapshot: staffDigest,
      clientUpdatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    device2StaffDb.collection("company_device_links").doc(staffLinkId).set({
      linkId: staffLinkId,
      companyId,
      deviceUid: "device2_staff_uid",
      indexId: empIndexId,
      recordType: "OWNER", // Escalation attempt blocked!
      appUserId: "emp_101",
      accessSecret: staffSecret,
      accessDigestSnapshot: staffDigest,
      clientUpdatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid accessSecret proves password knowledge -> link succeeds even with unrelated Gmail!
  await assertSucceeds(
    device2StaffDb.collection("company_device_links").doc(staffLinkId).set({
      linkId: staffLinkId,
      companyId,
      deviceUid: "device2_staff_uid",
      indexId: empIndexId,
      recordType: "EMPLOYEE",
      appUserId: "emp_101",
      accessSecret: staffSecret,
      accessDigestSnapshot: staffDigest,
      clientUpdatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Seed company records owned by ADMIN_UID
  await assertSucceeds(
    ownerADb.collection("price_list_items").doc("px_1").set({
      ownerUid: ADMIN_UID,
      companyId,
      appUserId: "",
      sharedWithTeam: true,
      productName: "Blackworm Boost",
      packSize: "1L",
      mrp: 900,
      dealerRate: 700,
      gstPercent: 18,
      category: "Liquid",
      notes: "",
      updatedByName: "Owner",
      clientUpdatedAtMillis: Date.now() - 1200,
      deleted: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    ownerADb.collection("sync_dealer_forms").doc("dealer_emp101").set({
      ownerUid: ADMIN_UID,
      companyId,
      appUserId: "emp_101",
      recordTitle: "Kisan Krushi Kendra",
      updatedByName: "Owner",
      clientUpdatedAtMillis: Date.now() - 1200,
      deleted: false,
      payloadJson: "{\"dealerName\":\"Kisan Krushi Kendra\"}",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    ownerADb.collection("sync_dealer_forms").doc("dealer_emp202").set({
      ownerUid: ADMIN_UID,
      companyId,
      appUserId: "emp_202",
      recordTitle: "Other Employee Dealer",
      updatedByName: "Owner",
      clientUpdatedAtMillis: Date.now() - 1200,
      deleted: false,
      payloadJson: "{\"dealerName\":\"Other\"}",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    ownerADb.collection("team_notices").doc("notice_u101").set({
      ownerUid: ADMIN_UID,
      companyId,
      recipientScope: "USER",
      targetUserId: "emp_101",
      targetOfficerName: "Shridhar Shinde",
      title: "Target Approved",
      message: "Check your sheet",
      moduleName: "Target Sheet",
      actorName: "Owner",
      actorRole: "Owner",
      actorIsAdmin: true,
      clientCreatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Device 2 (Linked EMPLOYEE) CAN read company account, shared price list, its own dealer form & notice
  // and CANNOT read emp_202's dealer form or modify company_accounts
  await assertSucceeds(device2StaffDb.collection("company_accounts").doc(companyId).get());
  await assertSucceeds(
    device2StaffDb.collection("price_list_items")
      .where("companyId", "==", companyId)
      .where("sharedWithTeam", "==", true)
      .get()
  );
  await assertSucceeds(
    device2StaffDb.collection("sync_dealer_forms")
      .where("companyId", "==", companyId)
      .where("appUserId", "==", "emp_101")
      .get()
  );
  await assertSucceeds(
    device2StaffDb.collection("team_notices")
      .where("companyId", "==", companyId)
      .where("recipientScope", "==", "USER")
      .where("targetUserId", "==", "emp_101")
      .get()
  );
  await assertFails(device2StaffDb.collection("sync_dealer_forms").doc("dealer_emp202").get());
  await assertFails(
    device2StaffDb.collection("company_accounts").doc(companyId).update({
      companyName: "Hijacked",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Device 3 links as OWNER using ownerSecret -> acts as full Company Admin on second device
  const ownerLinkId = `${companyId}_device3_owner_uid`;
  await assertSucceeds(
    device3OwnerDb.collection("company_device_links").doc(ownerLinkId).set({
      linkId: ownerLinkId,
      companyId,
      deviceUid: "device3_owner_uid",
      indexId: ownerIndexId,
      recordType: "OWNER",
      appUserId: "",
      accessSecret: ownerSecret,
      accessDigestSnapshot: ownerDigest,
      clientUpdatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    device3OwnerDb.collection("sync_dealer_forms").where("companyId", "==", companyId).get()
  );

  // Admin deactivates emp_101 -> Device 2 link is IMMEDIATELY revoked by rules!
  await assertSucceeds(
    ownerADb.collection("cloud_login_index").doc(empIndexId).update({
      accountStatus: "INACTIVE",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(device2StaffDb.collection("company_accounts").doc(companyId).get());
  await assertFails(
    device2StaffDb.collection("sync_dealer_forms")
      .where("companyId", "==", companyId)
      .where("appUserId", "==", "emp_101")
      .get()
  );
  // Device 3 (linked OWNER) still can list & clean up cloud_login_index
  await assertSucceeds(
    device3OwnerDb.collection("cloud_login_index").where("companyId", "==", companyId).get()
  );
});

test("Server-only auth_credentials are completely locked and Custom Token claims isolate company_users & sync data", async () => {
  const companyA = "BW-CLAIM01";
  const companyB = "BW-CLAIM02";
  const adminA = testEnv.authenticatedContext("admin_claim_a", {
    companyId: companyA,
    isAdmin: true,
    userId: "",
  }).firestore();
  const empA42 = testEnv.authenticatedContext("emp_claim_a_42", {
    companyId: companyA,
    isAdmin: false,
    userId: "emp_042",
  }).firestore();
  const empB01 = testEnv.authenticatedContext("emp_claim_b_01", {
    companyId: companyB,
    isAdmin: false,
    userId: "emp_b01",
  }).firestore();
  const anon = testEnv.unauthenticatedContext().firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("auth_credentials").doc("cred_owner_a").set({
      loginIdLower: "owner_a",
      passwordHash: "pbkdf2$dummy$hash",
      companyId: companyA,
    });
    await db.collection("company_accounts").doc(companyA).set({
      companyId: companyA,
      companyName: "Company A",
      ownerUid: "admin_claim_a",
      updatedAtMillis: Date.now(),
    });
    await db.collection("company_users").doc(companyA).collection("members").doc("emp_042").set({
      id: "emp_042",
      companyId: companyA,
      fullName: "Employee 42",
      accountStatus: "ACTIVE",
      isOwnerAdmin: false,
      allowedModuleIds: "target_sheet,traveling",
      updatedAtMillis: Date.now(),
    });
    await db.collection("company_users").doc(companyA).collection("members").doc("emp_043").set({
      id: "emp_043",
      companyId: companyA,
      fullName: "Employee 43",
      accountStatus: "ACTIVE",
      isOwnerAdmin: false,
      allowedModuleIds: "target_sheet",
      updatedAtMillis: Date.now(),
    });
    await db.collection("sync_target_sheets").doc("sheet_a_42").set({
      companyId: companyA,
      ownerUid: "admin_claim_a",
      appUserId: "emp_042",
      recordTitle: "FY26-27 Target",
      payloadJson: "{}",
      clientUpdatedAtMillis: Date.now() - 1000,
    });
  });

  // 1. NOBODY (unauthenticated, employee, or even company Admin) can read or write /auth_credentials
  await assertFails(anon.collection("auth_credentials").doc("cred_owner_a").get());
  await assertFails(empA42.collection("auth_credentials").doc("cred_owner_a").get());
  await assertFails(adminA.collection("auth_credentials").doc("cred_owner_a").get());
  await assertFails(
    adminA.collection("auth_credentials").doc("cred_owner_a").set({ loginIdLower: "hacked" })
  );

  // 2. Company Admin with custom token claims reads company_users directory; Employee can read ONLY self
  await assertSucceeds(adminA.collection("company_users").doc(companyA).collection("members").get());
  await assertSucceeds(empA42.collection("company_users").doc(companyA).collection("members").doc("emp_042").get());
  await assertFails(empA42.collection("company_users").doc(companyA).collection("members").doc("emp_043").get());
  await assertFails(empB01.collection("company_users").doc(companyA).collection("members").doc("emp_042").get());
  await assertFails(
    adminA.collection("company_users").doc(companyA).collection("members").doc("emp_new").set({
      id: "emp_new",
      companyId: companyA,
    })
  );

  // 3. Employee in Company A accesses company_accounts & own target sheet via Custom Token claims;
  // Company B user is blocked by strict tenant isolation
  await assertSucceeds(empA42.collection("company_accounts").doc(companyA).get());
  await assertSucceeds(empA42.collection("sync_target_sheets").doc("sheet_a_42").get());
  await assertFails(empB01.collection("company_accounts").doc(companyA).get());
  await assertFails(empB01.collection("sync_target_sheets").doc("sheet_a_42").get());
});

test("Direct Firestore multi-device flow: non-existent doc .get(), linked Owner creates/updates employees, and Employee syncs forms", async () => {
  const crypto = require("node:crypto");
  const sha256Hex = (txt) => crypto.createHash("sha256").update(txt, "utf8").digest("hex");
  const created = new Date(Date.now() - 5000);

  const device1OwnerDb = testEnv.authenticatedContext("owner_dev1_uid", {
    email: "owner.phone1@gmail.com",
    email_verified: true,
  }).firestore();
  const device2OwnerDb = testEnv.authenticatedContext("owner_dev2_uid", {
    email: "owner.phone2@gmail.com",
    email_verified: true,
  }).firestore();
  const device3EmpDb = testEnv.authenticatedContext("emp_dev3_uid", {
    email: "staff.phone3@gmail.com",
    email_verified: true,
  }).firestore();

  const companyId = "BW-MULTI1";
  const ownerSecret = sha256Hex(`bw_cloud_link_v1|${companyId}|owner1|Pass@123`);
  const ownerDigest = sha256Hex(ownerSecret);
  const empSecret = sha256Hex(`bw_cloud_link_v1|${companyId}|emp501|Emp@501`);
  const empDigest = sha256Hex(empSecret);

  // Device 1 checks new login index + creates company_accounts + owner index + device link
  await assertSucceeds(
    device1OwnerDb.collection("cloud_login_index")
      .where("deleted", "==", false)
      .where("loginIdLower", "==", "owner1")
      .limit(5)
      .get()
  );
  await assertSucceeds(
    device1OwnerDb.collection("company_accounts").doc(companyId).set({
      companyId,
      ownerUid: "owner_dev1_uid",
      ownerEmail: "owner.phone1@gmail.com",
      ownerFullName: "Main Owner",
      ownerMobile: "9876543210",
      ownerDob: "01/01/1980",
      ownerLoginId: "owner1",
      ownerPasswordHash: "sha256$salt01$hash0123456",
      ownerSealedPassword: "aesgcm$sealed",
      ownerRole: "Owner",
      companyName: "MULTI DEVICE AGRI",
      tagline: "GROWTH",
      cinNumber: "",
      gstNumber: "",
      address: "Pune",
      companyEmail: "info@multi.com",
      companyMobile: "9876543210",
      customerCareNumber: "",
      logoBase64: "",
      memberEmails: [],
      autoBackupEnabled: true,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );
  const ownerIdxId = `owner_${companyId}`;
  await assertSucceeds(
    device1OwnerDb.collection("cloud_login_index").doc(ownerIdxId).set({
      indexId: ownerIdxId,
      companyId,
      companyName: "MULTI DEVICE AGRI",
      ownerUid: "owner_dev1_uid",
      recordType: "OWNER",
      appUserId: "",
      loginIdLower: "owner1",
      empCodeLower: "",
      autoCodeLower: "",
      emailLower: "owner.phone1@gmail.com",
      fullName: "Main Owner",
      designation: "Owner",
      passwordHash: "sha256$salt01$hash0123456",
      accessDigest: ownerDigest,
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 1500,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Device 2 links as OWNER using Login ID + Password
  const dev2LinkId = `${companyId}_owner_dev2_uid`;
  // Checking non-existent device link doc first (as CloudConfigAndBackupService.upsertOwnerDeviceLink does)
  await assertSucceeds(device2OwnerDb.collection("company_device_links").doc(dev2LinkId).get());
  await assertSucceeds(
    device2OwnerDb.collection("company_device_links").doc(dev2LinkId).set({
      linkId: dev2LinkId,
      companyId,
      deviceUid: "owner_dev2_uid",
      indexId: ownerIdxId,
      recordType: "OWNER",
      appUserId: "",
      accessSecret: ownerSecret,
      accessDigestSnapshot: ownerDigest,
      clientUpdatedAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Device 2 (linked OWNER) creates Employee #501 in sync_user_forms & cloud_login_index after checking non-existent doc
  const empUserId = "user_501";
  const empIdxId = `emp_${companyId}_${empUserId}`;
  await assertSucceeds(device2OwnerDb.collection("sync_user_forms").doc(empUserId).get());
  await assertSucceeds(
    device2OwnerDb.collection("sync_user_forms").doc(empUserId).set({
      ownerUid: "owner_dev2_uid",
      companyId,
      appUserId: empUserId,
      assignedEmail: "emp501@multi.com",
      recordTitle: "Field Officer 501",
      updatedByName: "Main Owner",
      clientUpdatedAtMillis: Date.now() - 900,
      deleted: false,
      payloadJson: "{\"fullName\":\"Field Officer 501\",\"loginId\":\"emp501\"}",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    device2OwnerDb.collection("cloud_login_index").doc(empIdxId).set({
      indexId: empIdxId,
      companyId,
      companyName: "MULTI DEVICE AGRI",
      ownerUid: "owner_dev2_uid",
      recordType: "EMPLOYEE",
      appUserId: empUserId,
      loginIdLower: "emp501",
      empCodeLower: "bw-501",
      autoCodeLower: "u-501",
      emailLower: "emp501@multi.com",
      fullName: "Field Officer 501",
      designation: "Field Officer",
      passwordHash: "sha256$salt02$hash501",
      accessDigest: empDigest,
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 900,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Device 3 links as EMPLOYEE #501 using Login ID + Password + fetches own sync_user_forms + creates dealer form
  const dev3LinkId = `${companyId}_emp_dev3_uid`;
  await assertSucceeds(
    device3EmpDb.collection("company_device_links").doc(dev3LinkId).set({
      linkId: dev3LinkId,
      companyId,
      deviceUid: "emp_dev3_uid",
      indexId: empIdxId,
      recordType: "EMPLOYEE",
      appUserId: empUserId,
      accessSecret: empSecret,
      accessDigestSnapshot: empDigest,
      clientUpdatedAtMillis: Date.now() - 800,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(device3EmpDb.collection("sync_user_forms").doc(empUserId).get());

  // Device 3 checks non-existent dealer form before creating (mirrors CloudSyncEngine.pushEnvelope!)
  await assertSucceeds(device3EmpDb.collection("sync_dealer_forms").doc("dealer_501_1").get());
  await assertSucceeds(
    device3EmpDb.collection("sync_dealer_forms").doc("dealer_501_1").set({
      ownerUid: "emp_dev3_uid",
      companyId,
      appUserId: empUserId,
      recordTitle: "Jai Kisan Agro",
      updatedByName: "Field Officer 501",
      clientUpdatedAtMillis: Date.now() - 500,
      deleted: false,
      payloadJson: "{\"firmName\":\"Jai Kisan Agro\"}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Device 1 (original owner) and Device 2 (linked owner) both read Device 3's dealer form in real time, and Device 2 updates it
  await assertSucceeds(device1OwnerDb.collection("sync_dealer_forms").where("companyId", "==", companyId).get());
  await assertSucceeds(
    device2OwnerDb.collection("sync_dealer_forms").doc("dealer_501_1").update({
      recordTitle: "Jai Kisan Agro Approved",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Approval history is strictly append-only immutable, ASM can review daily punches, and live locations are owner-restricted", async () => {
  const created = new Date(Date.now() - 10000);
  const companyId = "bw_ops_company";
  const ownerDb = testEnv.authenticatedContext("owner_uid", {
    email: "owner@blackworm.in",
    email_verified: true,
  }).firestore();
  const asmDb = testEnv.authenticatedContext("asm_uid").firestore();
  const foDb = testEnv.authenticatedContext("fo_uid").firestore();

  const sha256Hex = (s) => require("node:crypto").createHash("sha256").update(s, "utf8").digest("hex");
  const asmSecret = "asm_secret_0001_000000000000000000000000000000000000000000000001";
  const asmDigest = sha256Hex(asmSecret);
  const foSecret = "fo_secret_0002_0000000000000000000000000000000000000000000000002";
  const foDigest = sha256Hex(foSecret);

  await assertSucceeds(
    ownerDb.collection("company_accounts").doc(companyId).set({
      companyId,
      ownerUid: "owner_uid",
      ownerEmail: "owner@blackworm.in",
      ownerFullName: "Pravin Waghmare",
      ownerMobile: "9876543210",
      ownerDob: "01/01/1980",
      ownerLoginId: "owner_login",
      ownerPasswordHash: "sha256$salt$hash",
      ownerSealedPassword: "sealed",
      ownerRole: "Owner",
      companyName: "BLACKWORM AGRITECH",
      tagline: "Agri",
      cinNumber: "",
      gstNumber: "",
      address: "",
      companyEmail: "",
      companyMobile: "",
      customerCareNumber: "",
      logoBase64: "",
      memberEmails: [],
      autoBackupEnabled: true,
      clientUpdatedAtMillis: Date.now() - 5000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ownerDb.collection("cloud_login_index").doc("idx_asm").set({
      indexId: "idx_asm",
      companyId,
      companyName: "BLACKWORM AGRITECH",
      ownerUid: "owner_uid",
      recordType: "EMPLOYEE",
      appUserId: "u_asm",
      loginIdLower: "asm1",
      empCodeLower: "bw-asm",
      autoCodeLower: "u-asm",
      emailLower: "",
      fullName: "ASM User",
      designation: "ASM",
      passwordHash: "sha256$salt$hashasm",
      accessDigest: asmDigest,
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 4000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ownerDb.collection("cloud_login_index").doc("idx_fo").set({
      indexId: "idx_fo",
      companyId,
      companyName: "BLACKWORM AGRITECH",
      ownerUid: "owner_uid",
      recordType: "EMPLOYEE",
      appUserId: "u_fo",
      loginIdLower: "fo1",
      empCodeLower: "bw-fo",
      autoCodeLower: "u-fo",
      emailLower: "",
      fullName: "Field Officer 1",
      designation: "Field Officer",
      passwordHash: "sha256$salt$hashfo",
      accessDigest: foDigest,
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 4000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    asmDb.collection("company_device_links").doc(`${companyId}_asm_uid`).set({
      linkId: `${companyId}_asm_uid`,
      companyId,
      deviceUid: "asm_uid",
      indexId: "idx_asm",
      recordType: "EMPLOYEE",
      appUserId: "u_asm",
      accessSecret: asmSecret,
      accessDigestSnapshot: asmDigest,
      clientUpdatedAtMillis: Date.now() - 3000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    foDb.collection("company_device_links").doc(`${companyId}_fo_uid`).set({
      linkId: `${companyId}_fo_uid`,
      companyId,
      deviceUid: "fo_uid",
      indexId: "idx_fo",
      recordType: "EMPLOYEE",
      appUserId: "u_fo",
      accessSecret: foSecret,
      accessDigestSnapshot: foDigest,
      clientUpdatedAtMillis: Date.now() - 3000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Field Officer creates daily punch
  await assertSucceeds(
    foDb.collection("sync_daily_punches").doc("dp_fo_1").set({
      ownerUid: "fo_uid",
      companyId,
      appUserId: "u_fo",
      recordTitle: "FO 1 Daily KM",
      updatedByName: "Field Officer 1",
      clientUpdatedAtMillis: Date.now() - 1000,
      deleted: false,
      payloadJson: "{\"openingKm\":1000,\"closingKm\":1065}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // ASM can read and approve/update Field Officer's daily punch
  await assertSucceeds(asmDb.collection("sync_daily_punches").doc("dp_fo_1").get());
  await assertSucceeds(
    asmDb.collection("sync_daily_punches").doc("dp_fo_1").update({
      recordTitle: "FO 1 Daily KM Approved",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Approval history log is create-only; nobody (not even owner) can update or delete it
  await assertSucceeds(
    asmDb.collection("approval_history_logs").doc("hist_1").set({
      ownerUid: "asm_uid",
      companyId,
      appUserId: "u_fo",
      targetRecordId: "dp_fo_1",
      entityType: "DAILY_PUNCH",
      officerName: "Field Officer 1",
      workDateKey: "2026-04-12",
      action: "APPROVED",
      actorUserId: "u_asm",
      actorName: "ASM User",
      actorRole: "ASM",
      remarks: "Verified",
      clientCreatedAtMillis: Date.now() - 400,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(ownerDb.collection("approval_history_logs").doc("hist_1").update({ action: "REJECTED" }));
  await assertFails(ownerDb.collection("approval_history_logs").doc("hist_1").delete());

  // Field Officer writes own live location; Owner can read it, ASM/other officers cannot
  await assertSucceeds(
    foDb.collection("user_live_locations").doc("loc_fo").set({
      ownerUid: "fo_uid",
      companyId,
      appUserId: "u_fo",
      fullName: "Field Officer 1",
      designation: "Field Officer",
      latitude: 17.03,
      longitude: 74.60,
      accuracyMeters: 12.0,
      addressHint: "Tasgaon",
      clientUpdatedAtMillis: Date.now() - 200,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(ownerDb.collection("user_live_locations").doc("loc_fo").get());
  await assertFails(asmDb.collection("user_live_locations").doc("loc_fo").get());
});

test("Expenses & Multi-Stage Orders enforce role permissions for FO, ASM, Dispatch, and cross-company isolation", async () => {
  const created = new Date(Date.now() - 10000);
  const companyId = "bw_phaseb_co";
  const otherCompanyId = "other_agri_co";
  const ownerDb = testEnv.authenticatedContext("owner_p2", {
    email: "owner2@blackworm.in",
    email_verified: true,
  }).firestore();
  const asmDb = testEnv.authenticatedContext("asm_p2").firestore();
  const dispatchDb = testEnv.authenticatedContext("dispatch_p2").firestore();
  const foDb = testEnv.authenticatedContext("fo_p2").firestore();
  const outsiderDb = testEnv.authenticatedContext("outsider_p2").firestore();

  const sha256Hex = (s) => require("node:crypto").createHash("sha256").update(s, "utf8").digest("hex");
  const asmSecret = "asm_secret_p2_00000000000000000000000000000000000000000000000001";
  const dispatchSecret = "dispatch_secret_p2_00000000000000000000000000000000000000000001";
  const foSecret = "fo_secret_p2_000000000000000000000000000000000000000000000000002";

  await assertSucceeds(
    ownerDb.collection("company_accounts").doc(companyId).set({
      companyId,
      ownerUid: "owner_p2",
      ownerEmail: "owner2@blackworm.in",
      ownerFullName: "Owner P2",
      ownerMobile: "9876543210",
      ownerDob: "01/01/1980",
      ownerLoginId: "owner_p2",
      ownerPasswordHash: "sha256$salt$hash",
      ownerSealedPassword: "sealed",
      ownerRole: "Owner",
      companyName: "BLACKWORM AGRITECH",
      tagline: "Agri",
      cinNumber: "",
      gstNumber: "",
      address: "",
      companyEmail: "",
      companyMobile: "",
      customerCareNumber: "",
      logoBase64: "",
      memberEmails: [],
      autoBackupEnabled: true,
      clientUpdatedAtMillis: Date.now() - 5000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ownerDb.collection("cloud_login_index").doc("idx_asm_p2").set({
      indexId: "idx_asm_p2",
      companyId,
      companyName: "BLACKWORM AGRITECH",
      ownerUid: "owner_p2",
      recordType: "EMPLOYEE",
      appUserId: "u_asm_p2",
      loginIdLower: "asmp2",
      empCodeLower: "bw-asm2",
      autoCodeLower: "u-asm2",
      emailLower: "",
      fullName: "ASM Two",
      designation: "ASM",
      passwordHash: "sha256$salt$hashasm2",
      accessDigest: sha256Hex(asmSecret),
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 4000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ownerDb.collection("cloud_login_index").doc("idx_disp_p2").set({
      indexId: "idx_disp_p2",
      companyId,
      companyName: "BLACKWORM AGRITECH",
      ownerUid: "owner_p2",
      recordType: "EMPLOYEE",
      appUserId: "u_disp_p2",
      loginIdLower: "dispp2",
      empCodeLower: "bw-disp2",
      autoCodeLower: "u-disp2",
      emailLower: "",
      fullName: "Dispatch Officer",
      designation: "Dispatch Department",
      passwordHash: "sha256$salt$hashdisp2",
      accessDigest: sha256Hex(dispatchSecret),
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 4000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ownerDb.collection("cloud_login_index").doc("idx_fo_p2").set({
      indexId: "idx_fo_p2",
      companyId,
      companyName: "BLACKWORM AGRITECH",
      ownerUid: "owner_p2",
      recordType: "EMPLOYEE",
      appUserId: "u_fo_p2",
      loginIdLower: "fop2",
      empCodeLower: "bw-fo2",
      autoCodeLower: "u-fo2",
      emailLower: "",
      fullName: "FO Two",
      designation: "Field Officer",
      passwordHash: "sha256$salt$hashfo2",
      accessDigest: sha256Hex(foSecret),
      accountStatus: "ACTIVE",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 4000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    asmDb.collection("company_device_links").doc(`${companyId}_asm_p2`).set({
      linkId: `${companyId}_asm_p2`,
      companyId,
      deviceUid: "asm_p2",
      indexId: "idx_asm_p2",
      recordType: "EMPLOYEE",
      appUserId: "u_asm_p2",
      accessSecret: asmSecret,
      accessDigestSnapshot: sha256Hex(asmSecret),
      clientUpdatedAtMillis: Date.now() - 3000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    dispatchDb.collection("company_device_links").doc(`${companyId}_dispatch_p2`).set({
      linkId: `${companyId}_dispatch_p2`,
      companyId,
      deviceUid: "dispatch_p2",
      indexId: "idx_disp_p2",
      recordType: "EMPLOYEE",
      appUserId: "u_disp_p2",
      accessSecret: dispatchSecret,
      accessDigestSnapshot: sha256Hex(dispatchSecret),
      clientUpdatedAtMillis: Date.now() - 3000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    foDb.collection("company_device_links").doc(`${companyId}_fo_p2`).set({
      linkId: `${companyId}_fo_p2`,
      companyId,
      deviceUid: "fo_p2",
      indexId: "idx_fo_p2",
      recordType: "EMPLOYEE",
      appUserId: "u_fo_p2",
      accessSecret: foSecret,
      accessDigestSnapshot: sha256Hex(foSecret),
      clientUpdatedAtMillis: Date.now() - 3000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Field Officer creates an expense claim
  await assertSucceeds(
    foDb.collection("sync_expenses").doc("exp_fo_1").set({
      ownerUid: "fo_p2",
      companyId,
      appUserId: "u_fo_p2",
      recordTitle: "FO Two Fuel ₹420",
      updatedByName: "FO Two",
      clientUpdatedAtMillis: Date.now() - 1000,
      deleted: false,
      payloadJson: "{\"status\":\"PENDING\",\"totalAmount\":420}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // ASM can read & approve expense; Dispatch CANNOT read or tamper with FO's expense; Outsider CANNOT read
  await assertSucceeds(asmDb.collection("sync_expenses").doc("exp_fo_1").get());
  await assertSucceeds(
    asmDb.collection("sync_expenses").doc("exp_fo_1").update({
      payloadJson: "{\"status\":\"APPROVED\",\"totalAmount\":420}",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(dispatchDb.collection("sync_expenses").doc("exp_fo_1").get());
  await assertFails(dispatchDb.collection("sync_expenses").doc("exp_fo_1").update({
    recordTitle: "Tampered",
    updatedAt: new Date(Date.now() - 400),
  }));
  await assertFails(outsiderDb.collection("sync_expenses").doc("exp_fo_1").get());

  // Field Officer creates an order; ASM approves; Dispatch reads, packs, and dispatches
  await assertSucceeds(
    foDb.collection("sync_orders").doc("ord_fo_1").set({
      ownerUid: "fo_p2",
      companyId,
      appUserId: "u_fo_p2",
      recordTitle: "ORD-100 • Kisan Agro (SUBMITTED)",
      updatedByName: "FO Two",
      clientUpdatedAtMillis: Date.now() - 900,
      deleted: false,
      payloadJson: "{\"orderNo\":\"ORD-100\",\"status\":\"SUBMITTED\"}",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(asmDb.collection("sync_orders").doc("ord_fo_1").get());
  await assertSucceeds(
    asmDb.collection("sync_orders").doc("ord_fo_1").update({
      recordTitle: "ORD-100 • Kisan Agro (APPROVED)",
      payloadJson: "{\"orderNo\":\"ORD-100\",\"status\":\"APPROVED\"}",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  await assertSucceeds(dispatchDb.collection("sync_orders").where("companyId", "==", companyId).get());
  await assertSucceeds(
    dispatchDb.collection("sync_orders").doc("ord_fo_1").update({
      recordTitle: "ORD-100 • Kisan Agro (DISPATCHED)",
      payloadJson: "{\"orderNo\":\"ORD-100\",\"status\":\"DISPATCHED\"}",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Outsider or unlinked company user cannot read or create cross-company orders
  await assertFails(outsiderDb.collection("sync_orders").doc("ord_fo_1").get());
  await assertFails(
    outsiderDb.collection("sync_orders").doc("ord_evil").set({
      ownerUid: "outsider_p2",
      companyId: otherCompanyId,
      appUserId: "evil",
      recordTitle: "Fake",
      updatedByName: "Evil",
      clientUpdatedAtMillis: Date.now() - 100,
      deleted: false,
      payloadJson: "{}",
      createdAt: created,
      updatedAt: created,
    })
  );
});
