import * as crypto from "node:crypto";
import { initializeApp, getApps } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import {
  buildAdminAuthUid,
  buildEmployeeAuthUid,
  deriveAccessDigest,
  deriveAccessSecret,
  FIRESTORE_DATABASE_ID,
  generateUniqueCompanyId,
  hashPasswordScrypt,
  isValidCompanyId,
  normalizeLoginKey,
  normalizeMobile10,
  normalizePersonName,
  parseAllowedModules,
  sanitizeIdToken,
  stripPlaintextSecretsFromUserPayload,
  verifyPasswordHash
} from "./core.js";

const adminApp = getApps().length > 0 ? getApps()[0] : initializeApp();
const adminAuth = getAuth(adminApp);
const db = getFirestore(adminApp, FIRESTORE_DATABASE_ID);

const COL_COMPANY_ACCOUNTS = "company_accounts";
const COL_AUTH_CREDENTIALS = "auth_credentials";
const COL_CLOUD_LOGIN_INDEX = "cloud_login_index";
const COL_COMPANY_DEVICE_LINKS = "company_device_links";
const COL_COMPANY_USERS = "company_users";
const COL_USER_FORMS = "sync_user_forms";

const FUNCTION_REGION = "asia-south1";

function requireString(val: unknown, label: string, minLen = 1, maxLen = 200): string {
  const s = typeof val === "string" ? val.trim() : "";
  if (s.length < minLen) {
    throw new HttpsError("invalid-argument", `${label} is required.`);
  }
  return s.slice(0, maxLen);
}

function optString(val: unknown, maxLen = 300): string {
  return typeof val === "string" ? val.trim().slice(0, maxLen) : "";
}

async function ensureAuthUserAndClaims(params: {
  uid: string;
  displayName: string;
  email?: string;
  disabled: boolean;
  claims: Record<string, unknown>;
}): Promise<void> {
  const cleanEmail = params.email && params.email.includes("@") ? params.email.trim().toLowerCase() : undefined;
  let existing: Awaited<ReturnType<typeof adminAuth.getUser>> | null = null;
  try {
    existing = await adminAuth.getUser(params.uid);
  } catch {
    existing = null;
  }

  if (!existing) {
    try {
      await adminAuth.createUser({
        uid: params.uid,
        displayName: params.displayName,
        ...(cleanEmail ? { email: cleanEmail, emailVerified: false } : {}),
        disabled: params.disabled
      });
    } catch (err: unknown) {
      // Fallback without email if that email belongs to another Firebase Auth account
      if (cleanEmail) {
        await adminAuth.createUser({
          uid: params.uid,
          displayName: params.displayName,
          disabled: params.disabled
        });
      } else {
        throw err;
      }
    }
  } else {
    await adminAuth.updateUser(params.uid, {
      displayName: params.displayName,
      disabled: params.disabled
    });
  }

  await adminAuth.setCustomUserClaims(params.uid, params.claims);
}

async function assertCallerIsCompanyAdmin(requestAuth: { uid: string; token?: Record<string, unknown> } | undefined, companyId: string): Promise<string> {
  if (!requestAuth?.uid) {
    throw new HttpsError("unauthenticated", "Admin authentication required.");
  }
  const cleanCompanyId = sanitizeIdToken(companyId.toUpperCase(), 64);
  if (!isValidCompanyId(cleanCompanyId)) {
    throw new HttpsError("invalid-argument", "Invalid Company ID.");
  }

  const token = requestAuth.token ?? {};
  if (token.isAdmin === true && token.companyId === cleanCompanyId) {
    return cleanCompanyId;
  }

  const companySnap = await db.collection(COL_COMPANY_ACCOUNTS).doc(cleanCompanyId).get();
  if (!companySnap.exists) {
    throw new HttpsError("not-found", `Company '${cleanCompanyId}' does not exist.`);
  }
  const companyData = companySnap.data() ?? {};
  const tokenEmail = typeof token.email === "string" && token.email_verified === true ? token.email.toLowerCase() : "";
  const isDirectOwner =
    companyData.ownerUid === requestAuth.uid ||
    (tokenEmail !== "" && String(companyData.ownerEmail ?? "").toLowerCase() === tokenEmail);

  if (isDirectOwner) {
    return cleanCompanyId;
  }

  const linkSnap = await db.collection(COL_COMPANY_DEVICE_LINKS).doc(`${cleanCompanyId}_${requestAuth.uid}`).get();
  if (linkSnap.exists && linkSnap.data()?.recordType === "OWNER") {
    return cleanCompanyId;
  }

  throw new HttpsError("permission-denied", "Only the Company Admin can perform user management operations.");
}

/**
 * 1. Admin First-Time Registration inside the mobile app.
 * Generates unique permanent Company ID, registers Admin in Firebase Auth (with custom claims),
 * stores Admin + Company profile in Cloud Firestore, and returns Custom Token to preserve Admin session.
 */
export const registerCompanyAdmin = onCall(
  { region: FUNCTION_REGION, enforceAppCheck: false },
  async (request) => {
    const data = (request.data ?? {}) as Record<string, unknown>;
    const fullName = requireString(data.fullName, "Full Name", 1, 100);
    const mobileNumber = normalizeMobile10(optString(data.mobileNumber, 24));
    if (mobileNumber.length !== 10) {
      throw new HttpsError("invalid-argument", "Enter a valid 10-digit Mobile Number.");
    }
    const emailId = requireString(data.emailId, "Email ID", 5, 128).toLowerCase();
    if (!emailId.includes("@") || !emailId.includes(".")) {
      throw new HttpsError("invalid-argument", "Enter a valid Email ID.");
    }
    const dateOfBirth = requireString(data.dateOfBirth, "Date of Birth", 4, 24);
    const loginId = requireString(data.loginId, "Login ID", 3, 50);
    const loginIdLower = normalizeLoginKey(loginId);
    const rawPassword = requireString(data.password, "Password", 4, 128);
    const companyName = optString(data.companyName, 120) || "BLACKWORM AGRITECH PVT LTD";
    const requestedCompanyId = sanitizeIdToken(optString(data.requestedCompanyId, 24).toUpperCase(), 24);

    let companyId = isValidCompanyId(requestedCompanyId) ? requestedCompanyId : generateUniqueCompanyId();
    for (let attempt = 0; attempt < 5; attempt++) {
      const existingCompany = await db.collection(COL_COMPANY_ACCOUNTS).doc(companyId).get();
      if (!existingCompany.exists) break;
      companyId = generateUniqueCompanyId();
    }

    const callerUid = request.auth?.uid?.trim();
    const adminUid = callerUid && callerUid.length > 0 ? callerUid : buildAdminAuthUid(companyId);
    const passwordHash = hashPasswordScrypt(rawPassword);
    const accessSecret = deriveAccessSecret(companyId, loginIdLower, rawPassword);
    const accessDigest = deriveAccessDigest(companyId, loginIdLower, rawPassword);
    const now = Date.now();
    const ownerIndexId = `owner_${sanitizeIdToken(companyId, 64)}`.slice(0, 128);

    const claims: Record<string, unknown> = {
      companyId,
      userId: "",
      role: "OWNER",
      isAdmin: true
    };

    await db.runTransaction(async (tx) => {
      const credRef = db.collection(COL_AUTH_CREDENTIALS).doc(loginIdLower);
      const credSnap = await tx.get(credRef);
      if (credSnap.exists) {
        throw new HttpsError("already-exists", `Login ID '${loginId}' is already registered. Choose another Login ID.`);
      }

      const compRef = db.collection(COL_COMPANY_ACCOUNTS).doc(companyId);
      const compSnap = await tx.get(compRef);
      if (compSnap.exists) {
        throw new HttpsError("already-exists", "Company ID collision occurred. Please retry.");
      }

      tx.set(compRef, {
        companyId,
        ownerUid: adminUid,
        ownerEmail: emailId,
        ownerFullName: fullName,
        ownerMobile: mobileNumber,
        ownerDob: dateOfBirth,
        ownerLoginId: loginId,
        ownerPasswordHash: passwordHash,
        ownerSealedPassword: "",
        ownerRole: "Owner",
        companyName,
        tagline: optString(data.tagline, 160) || "AGRICULTURE WITH NEW PERSPECTIVE",
        cinNumber: optString(data.cinNumber, 40),
        gstNumber: optString(data.gstNumber, 32),
        address: optString(data.address, 300),
        companyEmail: optString(data.companyEmail, 128) || emailId,
        companyMobile: optString(data.companyMobile, 24) || `+91 ${mobileNumber}`,
        customerCareNumber: optString(data.customerCareNumber, 24),
        logoBase64: "",
        memberEmails: [],
        autoBackupEnabled: true,
        clientUpdatedAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });

      tx.set(credRef, {
        loginIdLower,
        loginId,
        uid: adminUid,
        companyId,
        userId: "",
        recordType: "OWNER",
        fullName,
        designation: "Owner",
        empCode: "",
        emailLower: emailId,
        allowedModuleIds: "ALL",
        passwordHash,
        accessDigest,
        accountStatus: "ACTIVE",
        deleted: false,
        clientUpdatedAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });

      tx.set(db.collection(COL_CLOUD_LOGIN_INDEX).doc(ownerIndexId), {
        indexId: ownerIndexId,
        companyId,
        companyName,
        ownerUid: adminUid,
        recordType: "OWNER",
        appUserId: "",
        loginIdLower,
        empCodeLower: "",
        autoCodeLower: "",
        emailLower: emailId,
        fullName,
        designation: "Owner",
        passwordHash,
        accessDigest,
        accountStatus: "ACTIVE",
        deleted: false,
        clientUpdatedAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });

      tx.set(db.collection(COL_COMPANY_DEVICE_LINKS).doc(`${companyId}_${adminUid}`.slice(0, 128)), {
        linkId: `${companyId}_${adminUid}`.slice(0, 128),
        companyId,
        deviceUid: adminUid,
        indexId: ownerIndexId,
        recordType: "OWNER",
        appUserId: "",
        accessSecret,
        accessDigestSnapshot: accessDigest,
        clientUpdatedAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
    });

    await ensureAuthUserAndClaims({
      uid: adminUid,
      displayName: fullName,
      email: emailId,
      disabled: false,
      claims
    });

    const customToken = await adminAuth.createCustomToken(adminUid, claims);

    return {
      success: true,
      companyId,
      adminUid,
      customToken,
      companyName,
      serverUpdatedAtMillis: now
    };
  }
);

/**
 * 2. Admin Mobile User Creation & Update (100+ users).
 * Uses Firebase Admin SDK to create/update the Firebase Auth account + claims and stores the user
 * in Cloud Firestore atomically. Confirms success to mobile UI only after backend confirmation.
 */
export const createCompanyUser = onCall(
  { region: FUNCTION_REGION, enforceAppCheck: false },
  async (request) => {
    const data = (request.data ?? {}) as Record<string, unknown>;
    const rawCompanyId = requireString(data.companyId, "Company ID", 4, 64);
    const companyId = await assertCallerIsCompanyAdmin(request.auth, rawCompanyId);

    const fullName = requireString(data.fullName, "Name", 1, 100);
    const mobileNumber = normalizeMobile10(optString(data.mobileNumber, 24));
    if (mobileNumber.length !== 10) {
      throw new HttpsError("invalid-argument", "Valid 10-digit Mobile Number is required.");
    }
    const designation = requireString(data.designation, "Designation", 1, 60);
    const loginId = requireString(data.loginId, "Login ID", 3, 50);
    const loginIdLower = normalizeLoginKey(loginId);
    const rawPassword = optString(data.password, 128);
    const empCode = optString(data.empCode, 40);
    const emailId = optString(data.emailId, 128).toLowerCase();
    const accountStatus = optString(data.accountStatus, 32).toUpperCase() === "INACTIVE" ? "INACTIVE" : "ACTIVE";
    const allowedModuleIds = optString(data.allowedModuleIds, 500) || "target_sheet,user_form,dealer_management,traveling,price_list,outstanding";
    const isOwnerAdmin = data.isOwnerAdmin === true || designation.toLowerCase().includes("owner");
    const requestedUserId = sanitizeIdToken(optString(data.userId, 100), 100);
    const userId = requestedUserId || crypto.randomUUID();
    const authUid = buildEmployeeAuthUid(companyId, userId);

    // Check company-level duplicate Name / Mobile across existing active users in this company
    const existingCompanyUsers = await db
      .collection(COL_COMPANY_USERS)
      .doc(companyId)
      .collection("members")
      .where("deleted", "==", false)
      .get();

    const targetNormName = normalizePersonName(fullName);
    let existingUserDocData: Record<string, unknown> | null = null;
    for (const docSnap of existingCompanyUsers.docs) {
      const u = docSnap.data();
      if (docSnap.id === userId) {
        existingUserDocData = u;
        continue;
      }
      if (normalizePersonName(String(u.fullName ?? "")) === targetNormName) {
        throw new HttpsError("already-exists", `User '${String(u.fullName ?? fullName)}' already exists in this company.`);
      }
      if (normalizeMobile10(String(u.mobileNumber ?? "")) === mobileNumber) {
        throw new HttpsError("already-exists", `Mobile number '${mobileNumber}' is already registered for ${String(u.fullName ?? "another user")}.`);
      }
      if (empCode && String(u.empCode ?? "").toLowerCase() === empCode.toLowerCase()) {
        throw new HttpsError("already-exists", `Employee Code '${empCode}' is already assigned.`);
      }
    }

    const isCreate = existingUserDocData === null;
    if (isCreate && rawPassword.length < 4) {
      throw new HttpsError("invalid-argument", "Password (minimum 4 characters) is required for new users.");
    }
    if (!isCreate && rawPassword.length > 0 && rawPassword.length < 4) {
      throw new HttpsError("invalid-argument", "Password must be at least 4 characters.");
    }

    const companySnap = await db.collection(COL_COMPANY_ACCOUNTS).doc(companyId).get();
    const companyData = companySnap.data() ?? {};
    const companyOwnerUid = String(companyData.ownerUid ?? request.auth!.uid);
    const companyName = String(companyData.companyName ?? "BLACKWORM AGRITECH");

    const now = Date.now();
    const passwordHash = rawPassword.length >= 4
      ? hashPasswordScrypt(rawPassword)
      : String(existingUserDocData?.passwordHash ?? "");
    if (!passwordHash) {
      throw new HttpsError("invalid-argument", "Password is required to create authentication credentials.");
    }

    const previousLoginLower = existingUserDocData ? normalizeLoginKey(String(existingUserDocData.loginId ?? "")) : "";
    const previousDigest = String(existingUserDocData?.accessDigest ?? "");
    const accessDigest = rawPassword.length >= 4
      ? deriveAccessDigest(companyId, loginIdLower, rawPassword)
      : (previousLoginLower === loginIdLower && previousDigest.length === 64
          ? previousDigest
          : crypto.createHash("sha256").update(`${companyId}|${userId}|${now}`).digest("hex"));

    const safePayloadJson = stripPlaintextSecretsFromUserPayload(
      optString(data.payloadJson, 240000),
      passwordHash
    );
    const empIndexId = `emp_${sanitizeIdToken(companyId, 40)}_${sanitizeIdToken(userId, 60)}`.slice(0, 128);
    const actorName = optString(data.actorName, 100) || String(companyData.ownerFullName ?? "Owner");

    const claims: Record<string, unknown> = {
      companyId,
      userId,
      role: designation,
      isAdmin: isOwnerAdmin,
      allowedModuleIds: parseAllowedModules(allowedModuleIds).slice(0, 20)
    };

    await db.runTransaction(async (tx) => {
      const newCredRef = db.collection(COL_AUTH_CREDENTIALS).doc(loginIdLower);
      const newCredSnap = await tx.get(newCredRef);
      if (newCredSnap.exists) {
        const existingOwnerUserId = String(newCredSnap.data()?.userId ?? "");
        const existingCredCompany = String(newCredSnap.data()?.companyId ?? "");
        const existingRecordType = String(newCredSnap.data()?.recordType ?? "");
        if (existingCredCompany !== companyId || existingRecordType === "OWNER" || existingOwnerUserId !== userId) {
          throw new HttpsError("already-exists", `Login ID '${loginId}' is already taken. Choose another Login ID.`);
        }
      }

      if (previousLoginLower && previousLoginLower !== loginIdLower) {
        tx.delete(db.collection(COL_AUTH_CREDENTIALS).doc(previousLoginLower));
      }

      tx.set(newCredRef, {
        loginIdLower,
        loginId,
        uid: authUid,
        companyId,
        userId,
        recordType: isOwnerAdmin ? "OWNER" : "EMPLOYEE",
        fullName,
        designation,
        empCode,
        emailLower: emailId,
        allowedModuleIds: isOwnerAdmin ? "ALL" : allowedModuleIds,
        passwordHash,
        accessDigest,
        accountStatus,
        deleted: false,
        clientUpdatedAtMillis: now,
        createdAt: isCreate ? FieldValue.serverTimestamp() : (newCredSnap.data()?.createdAt ?? FieldValue.serverTimestamp()),
        updatedAt: FieldValue.serverTimestamp()
      });

      const memberRef = db.collection(COL_COMPANY_USERS).doc(companyId).collection("members").doc(userId);
      tx.set(memberRef, {
        userId,
        authUid,
        companyId,
        fullName,
        mobileNumber,
        designation,
        empCode,
        emailId,
        loginId,
        loginIdLower,
        passwordHash,
        accessDigest,
        accountStatus,
        isOwnerAdmin,
        allowedModuleIds: isOwnerAdmin ? "ALL" : allowedModuleIds,
        deleted: false,
        updatedByName: actorName,
        clientUpdatedAtMillis: now,
        createdAt: existingUserDocData?.createdAt ?? FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });

      const syncFormRef = db.collection(COL_USER_FORMS).doc(userId);
      const syncFormSnap = await tx.get(syncFormRef);
      tx.set(syncFormRef, {
        ownerUid: companyOwnerUid,
        companyId,
        appUserId: userId,
        assignedEmail: emailId,
        recordTitle: fullName || empCode || "User",
        updatedByName: actorName,
        clientUpdatedAtMillis: now,
        deleted: false,
        payloadJson: safePayloadJson,
        createdAt: syncFormSnap.exists ? (syncFormSnap.data()?.createdAt ?? FieldValue.serverTimestamp()) : FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });

      tx.set(db.collection(COL_CLOUD_LOGIN_INDEX).doc(empIndexId), {
        indexId: empIndexId,
        companyId,
        companyName,
        ownerUid: companyOwnerUid,
        recordType: isOwnerAdmin ? "OWNER" : "EMPLOYEE",
        appUserId: userId,
        loginIdLower,
        empCodeLower: empCode.toLowerCase(),
        autoCodeLower: optString(data.autoCodeLabel, 60).toLowerCase(),
        emailLower: emailId,
        fullName,
        designation,
        passwordHash,
        accessDigest,
        accountStatus,
        deleted: false,
        clientUpdatedAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
    });

    await ensureAuthUserAndClaims({
      uid: authUid,
      displayName: fullName,
      email: emailId || undefined,
      disabled: accountStatus !== "ACTIVE",
      claims
    });

    if (accountStatus !== "ACTIVE") {
      await adminAuth.revokeRefreshTokens(authUid).catch(() => undefined);
    }

    return {
      success: true,
      userId,
      authUid,
      companyId,
      accountStatus,
      serverUpdatedAtMillis: now
    };
  }
);

/**
 * 3. Employee & Admin Device Login via ONLY Login ID and Password (NO Google login required).
 * Validates credentials against Admin SDK private `auth_credentials`, checks ACTIVE status,
 * refreshes claims + device link, and returns a Firebase Custom Token so client signs in seamlessly.
 */
export const loginWithLoginId = onCall(
  { region: FUNCTION_REGION, enforceAppCheck: false },
  async (request) => {
    const data = (request.data ?? {}) as Record<string, unknown>;
    const loginIdInput = requireString(data.loginId, "Login ID", 1, 100);
    const rawPassword = requireString(data.password, "Password", 1, 128);
    const loginKeyLower = normalizeLoginKey(loginIdInput);

    let credSnap = await db.collection(COL_AUTH_CREDENTIALS).doc(loginKeyLower).get();
    if (!credSnap.exists) {
      // Optional lookup by empCode or loginId case-insensitive match
      const byLogin = await db
        .collection(COL_AUTH_CREDENTIALS)
        .where("loginIdLower", "==", loginKeyLower)
        .limit(1)
        .get();
      if (!byLogin.empty) {
        credSnap = byLogin.docs[0];
      }
    }

    if (!credSnap.exists) {
      throw new HttpsError("unauthenticated", "Invalid Login ID or Password.");
    }

    const cred = credSnap.data() ?? {};
    if (cred.deleted === true) {
      throw new HttpsError("permission-denied", "Account has been removed. Contact Admin.");
    }
    if (!verifyPasswordHash(rawPassword, String(cred.passwordHash ?? ""))) {
      throw new HttpsError("unauthenticated", "Invalid Login ID or Password.");
    }
    if (String(cred.accountStatus ?? "ACTIVE").toUpperCase() !== "ACTIVE") {
      throw new HttpsError("permission-denied", "Account is deactivated. Contact Admin.");
    }

    const companyId = String(cred.companyId ?? "");
    const uid = String(cred.uid ?? "");
    const userId = String(cred.userId ?? "");
    const recordType = String(cred.recordType ?? "EMPLOYEE").toUpperCase();
    const isAdmin = recordType === "OWNER";

    if (!companyId || !uid) {
      throw new HttpsError("internal", "Account configuration is incomplete. Contact Admin.");
    }

    const companySnap = await db.collection(COL_COMPANY_ACCOUNTS).doc(companyId).get();
    if (!companySnap.exists) {
      throw new HttpsError("not-found", "Company account not found.");
    }
    const companyData = companySnap.data() ?? {};

    let userPayloadJson = "";
    let latestDesignation = String(cred.designation ?? (isAdmin ? "Owner" : "Field Officer"));
    let latestAllowedModules = String(cred.allowedModuleIds ?? "ALL");
    let latestFullName = String(cred.fullName ?? "");
    let latestEmpCode = String(cred.empCode ?? "");

    if (!isAdmin && userId) {
      const memberSnap = await db
        .collection(COL_COMPANY_USERS)
        .doc(companyId)
        .collection("members")
        .doc(userId)
        .get();
      if (memberSnap.exists) {
        const m = memberSnap.data() ?? {};
        if (m.deleted === true || String(m.accountStatus ?? "ACTIVE").toUpperCase() !== "ACTIVE") {
          throw new HttpsError("permission-denied", "Account is deactivated. Contact Admin.");
        }
        latestDesignation = String(m.designation ?? latestDesignation);
        latestAllowedModules = String(m.allowedModuleIds ?? latestAllowedModules);
        latestFullName = String(m.fullName ?? latestFullName);
        latestEmpCode = String(m.empCode ?? latestEmpCode);
      }

      const formSnap = await db.collection(COL_USER_FORMS).doc(userId).get();
      if (formSnap.exists) {
        userPayloadJson = String(formSnap.data()?.payloadJson ?? "");
      }
    }

    const claims: Record<string, unknown> = {
      companyId,
      userId,
      role: latestDesignation,
      isAdmin,
      ...(isAdmin ? {} : { allowedModuleIds: parseAllowedModules(latestAllowedModules).slice(0, 20) })
    };

    await ensureAuthUserAndClaims({
      uid,
      displayName: latestFullName || loginIdInput,
      email: optString(cred.emailLower, 128) || undefined,
      disabled: false,
      claims
    });

    // Ensure company_device_links & cloud_login_index remain valid for Firestore Rules compatibility
    const indexId = isAdmin
      ? `owner_${sanitizeIdToken(companyId, 64)}`.slice(0, 128)
      : `emp_${sanitizeIdToken(companyId, 40)}_${sanitizeIdToken(userId, 60)}`.slice(0, 128);
    const accessSecret = deriveAccessSecret(companyId, loginKeyLower, rawPassword);
    const accessDigest = deriveAccessDigest(companyId, loginKeyLower, rawPassword);
    const linkId = `${companyId}_${uid}`.slice(0, 128);
    const now = Date.now();

    await db.collection(COL_COMPANY_DEVICE_LINKS).doc(linkId).set({
      linkId,
      companyId,
      deviceUid: uid,
      indexId,
      recordType,
      appUserId: userId,
      accessSecret,
      accessDigestSnapshot: accessDigest,
      clientUpdatedAtMillis: now,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    }, { merge: true });

    const customToken = await adminAuth.createCustomToken(uid, claims);

    return {
      success: true,
      customToken,
      uid,
      companyId,
      userId,
      isAdmin,
      fullName: latestFullName,
      designation: latestDesignation,
      empCode: latestEmpCode,
      loginId: String(cred.loginId ?? loginIdInput),
      emailId: String(cred.emailLower ?? ""),
      allowedModuleIds: isAdmin ? "ALL" : latestAllowedModules,
      companyProfile: {
        companyId,
        companyName: String(companyData.companyName ?? "BLACKWORM AGRITECH PVT LTD"),
        tagline: String(companyData.tagline ?? "AGRICULTURE WITH NEW PERSPECTIVE"),
        cinNumber: String(companyData.cinNumber ?? ""),
        gstNumber: String(companyData.gstNumber ?? ""),
        address: String(companyData.address ?? ""),
        email: String(companyData.companyEmail ?? ""),
        mobileNumber: String(companyData.companyMobile ?? ""),
        customerCareNumber: String(companyData.customerCareNumber ?? ""),
        logoBase64: String(companyData.logoBase64 ?? ""),
        updatedAtMillis: Number(companyData.clientUpdatedAtMillis ?? now)
      },
      ownerProfile: isAdmin ? {
        ownerFullName: String(companyData.ownerFullName ?? latestFullName),
        ownerLoginId: String(companyData.ownerLoginId ?? loginIdInput),
        ownerPasswordHash: String(companyData.ownerPasswordHash ?? cred.passwordHash ?? ""),
        ownerMobile: String(companyData.ownerMobile ?? ""),
        ownerEmail: String(companyData.ownerEmail ?? ""),
        ownerDob: String(companyData.ownerDob ?? ""),
        ownerRole: String(companyData.ownerRole ?? "Owner"),
        autoBackupEnabled: companyData.autoBackupEnabled !== false
      } : null,
      userPayloadJson
    };
  }
);

/**
 * 4. Admin-only User Activation / Deactivation.
 * Disables/Enables Firebase Auth user and updates Firestore atomically.
 */
export const setCompanyUserStatus = onCall(
  { region: FUNCTION_REGION, enforceAppCheck: false },
  async (request) => {
    const data = (request.data ?? {}) as Record<string, unknown>;
    const companyId = await assertCallerIsCompanyAdmin(request.auth, requireString(data.companyId, "Company ID", 4, 64));
    const userId = requireString(data.userId, "User ID", 1, 100);
    const active = data.active === true;
    const status = active ? "ACTIVE" : "INACTIVE";
    const now = Date.now();

    const memberRef = db.collection(COL_COMPANY_USERS).doc(companyId).collection("members").doc(userId);
    const memberSnap = await memberRef.get();
    if (!memberSnap.exists) {
      throw new HttpsError("not-found", "User account not found in company directory.");
    }
    const member = memberSnap.data() ?? {};
    const loginIdLower = normalizeLoginKey(String(member.loginIdLower ?? member.loginId ?? ""));
    const authUid = String(member.authUid ?? buildEmployeeAuthUid(companyId, userId));
    const empIndexId = `emp_${sanitizeIdToken(companyId, 40)}_${sanitizeIdToken(userId, 60)}`.slice(0, 128);

    await memberRef.update({
      accountStatus: status,
      clientUpdatedAtMillis: now,
      updatedAt: FieldValue.serverTimestamp()
    });

    if (loginIdLower) {
      await db.collection(COL_AUTH_CREDENTIALS).doc(loginIdLower).update({
        accountStatus: status,
        clientUpdatedAtMillis: now,
        updatedAt: FieldValue.serverTimestamp()
      }).catch(() => undefined);
    }

    await db.collection(COL_CLOUD_LOGIN_INDEX).doc(empIndexId).update({
      accountStatus: status,
      clientUpdatedAtMillis: now,
      updatedAt: FieldValue.serverTimestamp()
    }).catch(() => undefined);

    const formRef = db.collection(COL_USER_FORMS).doc(userId);
    const formSnap = await formRef.get();
    if (formSnap.exists) {
      let updatedPayload = String(formSnap.data()?.payloadJson ?? "{}");
      try {
        const obj = JSON.parse(updatedPayload);
        obj.accountStatus = status;
        obj.updatedAtMillis = now;
        updatedPayload = JSON.stringify(obj);
      } catch {
        // Ignore parse failures
      }
      await formRef.update({
        clientUpdatedAtMillis: now,
        payloadJson: updatedPayload,
        updatedAt: FieldValue.serverTimestamp()
      });
    }

    await adminAuth.updateUser(authUid, { disabled: !active }).catch(() => undefined);
    if (!active) {
      await adminAuth.revokeRefreshTokens(authUid).catch(() => undefined);
    }

    return { success: true, userId, accountStatus: status, serverUpdatedAtMillis: now };
  }
);

/**
 * 5. Admin-only User Deletion.
 */
export const deleteCompanyUser = onCall(
  { region: FUNCTION_REGION, enforceAppCheck: false },
  async (request) => {
    const data = (request.data ?? {}) as Record<string, unknown>;
    const companyId = await assertCallerIsCompanyAdmin(request.auth, requireString(data.companyId, "Company ID", 4, 64));
    const userId = requireString(data.userId, "User ID", 1, 100);
    const actorName = optString(data.actorName, 100) || "Owner";
    const now = Date.now();

    const memberRef = db.collection(COL_COMPANY_USERS).doc(companyId).collection("members").doc(userId);
    const memberSnap = await memberRef.get();
    const member = memberSnap.data() ?? {};
    const loginIdLower = normalizeLoginKey(String(member.loginIdLower ?? member.loginId ?? ""));
    const authUid = String(member.authUid ?? buildEmployeeAuthUid(companyId, userId));
    const empIndexId = `emp_${sanitizeIdToken(companyId, 40)}_${sanitizeIdToken(userId, 60)}`.slice(0, 128);

    if (memberSnap.exists) {
      await memberRef.update({
        deleted: true,
        accountStatus: "INACTIVE",
        updatedByName: actorName,
        clientUpdatedAtMillis: now,
        updatedAt: FieldValue.serverTimestamp()
      });
    }
    if (loginIdLower) {
      await db.collection(COL_AUTH_CREDENTIALS).doc(loginIdLower).delete().catch(() => undefined);
    }
    await db.collection(COL_CLOUD_LOGIN_INDEX).doc(empIndexId).update({
      deleted: true,
      accountStatus: "INACTIVE",
      clientUpdatedAtMillis: now,
      updatedAt: FieldValue.serverTimestamp()
    }).catch(() => undefined);

    const formRef = db.collection(COL_USER_FORMS).doc(userId);
    const formSnap = await formRef.get();
    if (formSnap.exists) {
      await formRef.update({
        deleted: true,
        updatedByName: actorName,
        clientUpdatedAtMillis: now,
        updatedAt: FieldValue.serverTimestamp()
      });
    }

    await adminAuth.deleteUser(authUid).catch(() => undefined);
    return { success: true, userId, serverUpdatedAtMillis: now };
  }
);
