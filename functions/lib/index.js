"use strict";
var __createBinding = (this && this.__createBinding) || (Object.create ? (function(o, m, k, k2) {
    if (k2 === undefined) k2 = k;
    var desc = Object.getOwnPropertyDescriptor(m, k);
    if (!desc || ("get" in desc ? !m.__esModule : desc.writable || desc.configurable)) {
      desc = { enumerable: true, get: function() { return m[k]; } };
    }
    Object.defineProperty(o, k2, desc);
}) : (function(o, m, k, k2) {
    if (k2 === undefined) k2 = k;
    o[k2] = m[k];
}));
var __setModuleDefault = (this && this.__setModuleDefault) || (Object.create ? (function(o, v) {
    Object.defineProperty(o, "default", { enumerable: true, value: v });
}) : function(o, v) {
    o["default"] = v;
});
var __importStar = (this && this.__importStar) || (function () {
    var ownKeys = function(o) {
        ownKeys = Object.getOwnPropertyNames || function (o) {
            var ar = [];
            for (var k in o) if (Object.prototype.hasOwnProperty.call(o, k)) ar[ar.length] = k;
            return ar;
        };
        return ownKeys(o);
    };
    return function (mod) {
        if (mod && mod.__esModule) return mod;
        var result = {};
        if (mod != null) for (var k = ownKeys(mod), i = 0; i < k.length; i++) if (k[i] !== "default") __createBinding(result, mod, k[i]);
        __setModuleDefault(result, mod);
        return result;
    };
})();
Object.defineProperty(exports, "__esModule", { value: true });
exports.deleteCompanyUser = exports.setCompanyUserStatus = exports.loginWithLoginId = exports.createCompanyUser = exports.registerCompanyAdmin = void 0;
const crypto = __importStar(require("node:crypto"));
const app_1 = require("firebase-admin/app");
const auth_1 = require("firebase-admin/auth");
const firestore_1 = require("firebase-admin/firestore");
const https_1 = require("firebase-functions/v2/https");
const core_js_1 = require("./core.js");
const adminApp = (0, app_1.getApps)().length > 0 ? (0, app_1.getApps)()[0] : (0, app_1.initializeApp)();
const adminAuth = (0, auth_1.getAuth)(adminApp);
const db = (0, firestore_1.getFirestore)(adminApp, core_js_1.FIRESTORE_DATABASE_ID);
const COL_COMPANY_ACCOUNTS = "company_accounts";
const COL_AUTH_CREDENTIALS = "auth_credentials";
const COL_CLOUD_LOGIN_INDEX = "cloud_login_index";
const COL_COMPANY_DEVICE_LINKS = "company_device_links";
const COL_COMPANY_USERS = "company_users";
const COL_USER_FORMS = "sync_user_forms";
const FUNCTION_REGION = "asia-south1";
function requireString(val, label, minLen = 1, maxLen = 200) {
    const s = typeof val === "string" ? val.trim() : "";
    if (s.length < minLen) {
        throw new https_1.HttpsError("invalid-argument", `${label} is required.`);
    }
    return s.slice(0, maxLen);
}
function optString(val, maxLen = 300) {
    return typeof val === "string" ? val.trim().slice(0, maxLen) : "";
}
async function ensureAuthUserAndClaims(params) {
    const cleanEmail = params.email && params.email.includes("@") ? params.email.trim().toLowerCase() : undefined;
    let existing = null;
    try {
        existing = await adminAuth.getUser(params.uid);
    }
    catch {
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
        }
        catch (err) {
            // Fallback without email if that email belongs to another Firebase Auth account
            if (cleanEmail) {
                await adminAuth.createUser({
                    uid: params.uid,
                    displayName: params.displayName,
                    disabled: params.disabled
                });
            }
            else {
                throw err;
            }
        }
    }
    else {
        await adminAuth.updateUser(params.uid, {
            displayName: params.displayName,
            disabled: params.disabled
        });
    }
    await adminAuth.setCustomUserClaims(params.uid, params.claims);
}
async function assertCallerIsCompanyAdmin(requestAuth, companyId) {
    if (!requestAuth?.uid) {
        throw new https_1.HttpsError("unauthenticated", "Admin authentication required.");
    }
    const cleanCompanyId = (0, core_js_1.sanitizeIdToken)(companyId.toUpperCase(), 64);
    if (!(0, core_js_1.isValidCompanyId)(cleanCompanyId)) {
        throw new https_1.HttpsError("invalid-argument", "Invalid Company ID.");
    }
    const token = requestAuth.token ?? {};
    if (token.isAdmin === true && token.companyId === cleanCompanyId) {
        return cleanCompanyId;
    }
    const companySnap = await db.collection(COL_COMPANY_ACCOUNTS).doc(cleanCompanyId).get();
    if (!companySnap.exists) {
        throw new https_1.HttpsError("not-found", `Company '${cleanCompanyId}' does not exist.`);
    }
    const companyData = companySnap.data() ?? {};
    const tokenEmail = typeof token.email === "string" && token.email_verified === true ? token.email.toLowerCase() : "";
    const isDirectOwner = companyData.ownerUid === requestAuth.uid ||
        (tokenEmail !== "" && String(companyData.ownerEmail ?? "").toLowerCase() === tokenEmail);
    if (isDirectOwner) {
        return cleanCompanyId;
    }
    const linkSnap = await db.collection(COL_COMPANY_DEVICE_LINKS).doc(`${cleanCompanyId}_${requestAuth.uid}`).get();
    if (linkSnap.exists && linkSnap.data()?.recordType === "OWNER") {
        return cleanCompanyId;
    }
    throw new https_1.HttpsError("permission-denied", "Only the Company Admin can perform user management operations.");
}
/**
 * 1. Admin First-Time Registration inside the mobile app.
 * Generates unique permanent Company ID, registers Admin in Firebase Auth (with custom claims),
 * stores Admin + Company profile in Cloud Firestore, and returns Custom Token to preserve Admin session.
 */
exports.registerCompanyAdmin = (0, https_1.onCall)({ region: FUNCTION_REGION, enforceAppCheck: false }, async (request) => {
    const data = (request.data ?? {});
    const fullName = requireString(data.fullName, "Full Name", 1, 100);
    const mobileNumber = (0, core_js_1.normalizeMobile10)(optString(data.mobileNumber, 24));
    if (mobileNumber.length !== 10) {
        throw new https_1.HttpsError("invalid-argument", "Enter a valid 10-digit Mobile Number.");
    }
    const emailId = requireString(data.emailId, "Email ID", 5, 128).toLowerCase();
    if (!emailId.includes("@") || !emailId.includes(".")) {
        throw new https_1.HttpsError("invalid-argument", "Enter a valid Email ID.");
    }
    const dateOfBirth = requireString(data.dateOfBirth, "Date of Birth", 4, 24);
    const loginId = requireString(data.loginId, "Login ID", 3, 50);
    const loginIdLower = (0, core_js_1.normalizeLoginKey)(loginId);
    const rawPassword = requireString(data.password, "Password", 4, 128);
    const companyName = optString(data.companyName, 120) || "BLACKWORM AGRITECH PVT LTD";
    const requestedCompanyId = (0, core_js_1.sanitizeIdToken)(optString(data.requestedCompanyId, 24).toUpperCase(), 24);
    let companyId = (0, core_js_1.isValidCompanyId)(requestedCompanyId) ? requestedCompanyId : (0, core_js_1.generateUniqueCompanyId)();
    for (let attempt = 0; attempt < 5; attempt++) {
        const existingCompany = await db.collection(COL_COMPANY_ACCOUNTS).doc(companyId).get();
        if (!existingCompany.exists)
            break;
        companyId = (0, core_js_1.generateUniqueCompanyId)();
    }
    const callerUid = request.auth?.uid?.trim();
    const adminUid = callerUid && callerUid.length > 0 ? callerUid : (0, core_js_1.buildAdminAuthUid)(companyId);
    const passwordHash = (0, core_js_1.hashPasswordScrypt)(rawPassword);
    const accessSecret = (0, core_js_1.deriveAccessSecret)(companyId, loginIdLower, rawPassword);
    const accessDigest = (0, core_js_1.deriveAccessDigest)(companyId, loginIdLower, rawPassword);
    const now = Date.now();
    const ownerIndexId = `owner_${(0, core_js_1.sanitizeIdToken)(companyId, 64)}`.slice(0, 128);
    const claims = {
        companyId,
        userId: "",
        role: "OWNER",
        isAdmin: true
    };
    await db.runTransaction(async (tx) => {
        const credRef = db.collection(COL_AUTH_CREDENTIALS).doc(loginIdLower);
        const credSnap = await tx.get(credRef);
        if (credSnap.exists) {
            throw new https_1.HttpsError("already-exists", `Login ID '${loginId}' is already registered. Choose another Login ID.`);
        }
        const compRef = db.collection(COL_COMPANY_ACCOUNTS).doc(companyId);
        const compSnap = await tx.get(compRef);
        if (compSnap.exists) {
            throw new https_1.HttpsError("already-exists", "Company ID collision occurred. Please retry.");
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
            createdAt: firestore_1.FieldValue.serverTimestamp(),
            updatedAt: firestore_1.FieldValue.serverTimestamp()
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
            createdAt: firestore_1.FieldValue.serverTimestamp(),
            updatedAt: firestore_1.FieldValue.serverTimestamp()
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
            createdAt: firestore_1.FieldValue.serverTimestamp(),
            updatedAt: firestore_1.FieldValue.serverTimestamp()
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
            createdAt: firestore_1.FieldValue.serverTimestamp(),
            updatedAt: firestore_1.FieldValue.serverTimestamp()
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
});
/**
 * 2. Admin Mobile User Creation & Update (100+ users).
 * Uses Firebase Admin SDK to create/update the Firebase Auth account + claims and stores the user
 * in Cloud Firestore atomically. Confirms success to mobile UI only after backend confirmation.
 */
exports.createCompanyUser = (0, https_1.onCall)({ region: FUNCTION_REGION, enforceAppCheck: false }, async (request) => {
    const data = (request.data ?? {});
    const rawCompanyId = requireString(data.companyId, "Company ID", 4, 64);
    const companyId = await assertCallerIsCompanyAdmin(request.auth, rawCompanyId);
    const fullName = requireString(data.fullName, "Name", 1, 100);
    const mobileNumber = (0, core_js_1.normalizeMobile10)(optString(data.mobileNumber, 24));
    if (mobileNumber.length !== 10) {
        throw new https_1.HttpsError("invalid-argument", "Valid 10-digit Mobile Number is required.");
    }
    const designation = requireString(data.designation, "Designation", 1, 60);
    const loginId = requireString(data.loginId, "Login ID", 3, 50);
    const loginIdLower = (0, core_js_1.normalizeLoginKey)(loginId);
    const rawPassword = optString(data.password, 128);
    const empCode = optString(data.empCode, 40);
    const emailId = optString(data.emailId, 128).toLowerCase();
    const accountStatus = optString(data.accountStatus, 32).toUpperCase() === "INACTIVE" ? "INACTIVE" : "ACTIVE";
    const allowedModuleIds = optString(data.allowedModuleIds, 500) || "target_sheet,user_form,dealer_management,traveling,price_list,outstanding";
    const isOwnerAdmin = data.isOwnerAdmin === true || designation.toLowerCase().includes("owner");
    const requestedUserId = (0, core_js_1.sanitizeIdToken)(optString(data.userId, 100), 100);
    const userId = requestedUserId || crypto.randomUUID();
    const authUid = (0, core_js_1.buildEmployeeAuthUid)(companyId, userId);
    // Check company-level duplicate Name / Mobile across existing active users in this company
    const existingCompanyUsers = await db
        .collection(COL_COMPANY_USERS)
        .doc(companyId)
        .collection("members")
        .where("deleted", "==", false)
        .get();
    const targetNormName = (0, core_js_1.normalizePersonName)(fullName);
    let existingUserDocData = null;
    for (const docSnap of existingCompanyUsers.docs) {
        const u = docSnap.data();
        if (docSnap.id === userId) {
            existingUserDocData = u;
            continue;
        }
        if ((0, core_js_1.normalizePersonName)(String(u.fullName ?? "")) === targetNormName) {
            throw new https_1.HttpsError("already-exists", `User '${String(u.fullName ?? fullName)}' already exists in this company.`);
        }
        if ((0, core_js_1.normalizeMobile10)(String(u.mobileNumber ?? "")) === mobileNumber) {
            throw new https_1.HttpsError("already-exists", `Mobile number '${mobileNumber}' is already registered for ${String(u.fullName ?? "another user")}.`);
        }
        if (empCode && String(u.empCode ?? "").toLowerCase() === empCode.toLowerCase()) {
            throw new https_1.HttpsError("already-exists", `Employee Code '${empCode}' is already assigned.`);
        }
    }
    const isCreate = existingUserDocData === null;
    if (isCreate && rawPassword.length < 4) {
        throw new https_1.HttpsError("invalid-argument", "Password (minimum 4 characters) is required for new users.");
    }
    if (!isCreate && rawPassword.length > 0 && rawPassword.length < 4) {
        throw new https_1.HttpsError("invalid-argument", "Password must be at least 4 characters.");
    }
    const companySnap = await db.collection(COL_COMPANY_ACCOUNTS).doc(companyId).get();
    const companyData = companySnap.data() ?? {};
    const companyOwnerUid = String(companyData.ownerUid ?? request.auth.uid);
    const companyName = String(companyData.companyName ?? "BLACKWORM AGRITECH");
    const now = Date.now();
    const passwordHash = rawPassword.length >= 4
        ? (0, core_js_1.hashPasswordScrypt)(rawPassword)
        : String(existingUserDocData?.passwordHash ?? "");
    if (!passwordHash) {
        throw new https_1.HttpsError("invalid-argument", "Password is required to create authentication credentials.");
    }
    const previousLoginLower = existingUserDocData ? (0, core_js_1.normalizeLoginKey)(String(existingUserDocData.loginId ?? "")) : "";
    const previousDigest = String(existingUserDocData?.accessDigest ?? "");
    const accessDigest = rawPassword.length >= 4
        ? (0, core_js_1.deriveAccessDigest)(companyId, loginIdLower, rawPassword)
        : (previousLoginLower === loginIdLower && previousDigest.length === 64
            ? previousDigest
            : crypto.createHash("sha256").update(`${companyId}|${userId}|${now}`).digest("hex"));
    const safePayloadJson = (0, core_js_1.stripPlaintextSecretsFromUserPayload)(optString(data.payloadJson, 240000), passwordHash);
    const empIndexId = `emp_${(0, core_js_1.sanitizeIdToken)(companyId, 40)}_${(0, core_js_1.sanitizeIdToken)(userId, 60)}`.slice(0, 128);
    const actorName = optString(data.actorName, 100) || String(companyData.ownerFullName ?? "Owner");
    const claims = {
        companyId,
        userId,
        role: designation,
        isAdmin: isOwnerAdmin,
        allowedModuleIds: (0, core_js_1.parseAllowedModules)(allowedModuleIds).slice(0, 20)
    };
    await db.runTransaction(async (tx) => {
        const newCredRef = db.collection(COL_AUTH_CREDENTIALS).doc(loginIdLower);
        const newCredSnap = await tx.get(newCredRef);
        if (newCredSnap.exists) {
            const existingOwnerUserId = String(newCredSnap.data()?.userId ?? "");
            const existingCredCompany = String(newCredSnap.data()?.companyId ?? "");
            const existingRecordType = String(newCredSnap.data()?.recordType ?? "");
            if (existingCredCompany !== companyId || existingRecordType === "OWNER" || existingOwnerUserId !== userId) {
                throw new https_1.HttpsError("already-exists", `Login ID '${loginId}' is already taken. Choose another Login ID.`);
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
            createdAt: isCreate ? firestore_1.FieldValue.serverTimestamp() : (newCredSnap.data()?.createdAt ?? firestore_1.FieldValue.serverTimestamp()),
            updatedAt: firestore_1.FieldValue.serverTimestamp()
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
            createdAt: existingUserDocData?.createdAt ?? firestore_1.FieldValue.serverTimestamp(),
            updatedAt: firestore_1.FieldValue.serverTimestamp()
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
            createdAt: syncFormSnap.exists ? (syncFormSnap.data()?.createdAt ?? firestore_1.FieldValue.serverTimestamp()) : firestore_1.FieldValue.serverTimestamp(),
            updatedAt: firestore_1.FieldValue.serverTimestamp()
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
            createdAt: firestore_1.FieldValue.serverTimestamp(),
            updatedAt: firestore_1.FieldValue.serverTimestamp()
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
});
/**
 * 3. Employee & Admin Device Login via ONLY Login ID and Password (NO Google login required).
 * Validates credentials against Admin SDK private `auth_credentials`, checks ACTIVE status,
 * refreshes claims + device link, and returns a Firebase Custom Token so client signs in seamlessly.
 */
exports.loginWithLoginId = (0, https_1.onCall)({ region: FUNCTION_REGION, enforceAppCheck: false }, async (request) => {
    const data = (request.data ?? {});
    const loginIdInput = requireString(data.loginId, "Login ID", 1, 100);
    const rawPassword = requireString(data.password, "Password", 1, 128);
    const loginKeyLower = (0, core_js_1.normalizeLoginKey)(loginIdInput);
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
        throw new https_1.HttpsError("unauthenticated", "Invalid Login ID or Password.");
    }
    const cred = credSnap.data() ?? {};
    if (cred.deleted === true) {
        throw new https_1.HttpsError("permission-denied", "Account has been removed. Contact Admin.");
    }
    if (!(0, core_js_1.verifyPasswordHash)(rawPassword, String(cred.passwordHash ?? ""))) {
        throw new https_1.HttpsError("unauthenticated", "Invalid Login ID or Password.");
    }
    if (String(cred.accountStatus ?? "ACTIVE").toUpperCase() !== "ACTIVE") {
        throw new https_1.HttpsError("permission-denied", "Account is deactivated. Contact Admin.");
    }
    const companyId = String(cred.companyId ?? "");
    const uid = String(cred.uid ?? "");
    const userId = String(cred.userId ?? "");
    const recordType = String(cred.recordType ?? "EMPLOYEE").toUpperCase();
    const isAdmin = recordType === "OWNER";
    if (!companyId || !uid) {
        throw new https_1.HttpsError("internal", "Account configuration is incomplete. Contact Admin.");
    }
    const companySnap = await db.collection(COL_COMPANY_ACCOUNTS).doc(companyId).get();
    if (!companySnap.exists) {
        throw new https_1.HttpsError("not-found", "Company account not found.");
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
                throw new https_1.HttpsError("permission-denied", "Account is deactivated. Contact Admin.");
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
    const claims = {
        companyId,
        userId,
        role: latestDesignation,
        isAdmin,
        ...(isAdmin ? {} : { allowedModuleIds: (0, core_js_1.parseAllowedModules)(latestAllowedModules).slice(0, 20) })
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
        ? `owner_${(0, core_js_1.sanitizeIdToken)(companyId, 64)}`.slice(0, 128)
        : `emp_${(0, core_js_1.sanitizeIdToken)(companyId, 40)}_${(0, core_js_1.sanitizeIdToken)(userId, 60)}`.slice(0, 128);
    const accessSecret = (0, core_js_1.deriveAccessSecret)(companyId, loginKeyLower, rawPassword);
    const accessDigest = (0, core_js_1.deriveAccessDigest)(companyId, loginKeyLower, rawPassword);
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
        createdAt: firestore_1.FieldValue.serverTimestamp(),
        updatedAt: firestore_1.FieldValue.serverTimestamp()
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
});
/**
 * 4. Admin-only User Activation / Deactivation.
 * Disables/Enables Firebase Auth user and updates Firestore atomically.
 */
exports.setCompanyUserStatus = (0, https_1.onCall)({ region: FUNCTION_REGION, enforceAppCheck: false }, async (request) => {
    const data = (request.data ?? {});
    const companyId = await assertCallerIsCompanyAdmin(request.auth, requireString(data.companyId, "Company ID", 4, 64));
    const userId = requireString(data.userId, "User ID", 1, 100);
    const active = data.active === true;
    const status = active ? "ACTIVE" : "INACTIVE";
    const now = Date.now();
    const memberRef = db.collection(COL_COMPANY_USERS).doc(companyId).collection("members").doc(userId);
    const memberSnap = await memberRef.get();
    if (!memberSnap.exists) {
        throw new https_1.HttpsError("not-found", "User account not found in company directory.");
    }
    const member = memberSnap.data() ?? {};
    const loginIdLower = (0, core_js_1.normalizeLoginKey)(String(member.loginIdLower ?? member.loginId ?? ""));
    const authUid = String(member.authUid ?? (0, core_js_1.buildEmployeeAuthUid)(companyId, userId));
    const empIndexId = `emp_${(0, core_js_1.sanitizeIdToken)(companyId, 40)}_${(0, core_js_1.sanitizeIdToken)(userId, 60)}`.slice(0, 128);
    await memberRef.update({
        accountStatus: status,
        clientUpdatedAtMillis: now,
        updatedAt: firestore_1.FieldValue.serverTimestamp()
    });
    if (loginIdLower) {
        await db.collection(COL_AUTH_CREDENTIALS).doc(loginIdLower).update({
            accountStatus: status,
            clientUpdatedAtMillis: now,
            updatedAt: firestore_1.FieldValue.serverTimestamp()
        }).catch(() => undefined);
    }
    await db.collection(COL_CLOUD_LOGIN_INDEX).doc(empIndexId).update({
        accountStatus: status,
        clientUpdatedAtMillis: now,
        updatedAt: firestore_1.FieldValue.serverTimestamp()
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
        }
        catch {
            // Ignore parse failures
        }
        await formRef.update({
            clientUpdatedAtMillis: now,
            payloadJson: updatedPayload,
            updatedAt: firestore_1.FieldValue.serverTimestamp()
        });
    }
    await adminAuth.updateUser(authUid, { disabled: !active }).catch(() => undefined);
    if (!active) {
        await adminAuth.revokeRefreshTokens(authUid).catch(() => undefined);
    }
    return { success: true, userId, accountStatus: status, serverUpdatedAtMillis: now };
});
/**
 * 5. Admin-only User Deletion.
 */
exports.deleteCompanyUser = (0, https_1.onCall)({ region: FUNCTION_REGION, enforceAppCheck: false }, async (request) => {
    const data = (request.data ?? {});
    const companyId = await assertCallerIsCompanyAdmin(request.auth, requireString(data.companyId, "Company ID", 4, 64));
    const userId = requireString(data.userId, "User ID", 1, 100);
    const actorName = optString(data.actorName, 100) || "Owner";
    const now = Date.now();
    const memberRef = db.collection(COL_COMPANY_USERS).doc(companyId).collection("members").doc(userId);
    const memberSnap = await memberRef.get();
    const member = memberSnap.data() ?? {};
    const loginIdLower = (0, core_js_1.normalizeLoginKey)(String(member.loginIdLower ?? member.loginId ?? ""));
    const authUid = String(member.authUid ?? (0, core_js_1.buildEmployeeAuthUid)(companyId, userId));
    const empIndexId = `emp_${(0, core_js_1.sanitizeIdToken)(companyId, 40)}_${(0, core_js_1.sanitizeIdToken)(userId, 60)}`.slice(0, 128);
    if (memberSnap.exists) {
        await memberRef.update({
            deleted: true,
            accountStatus: "INACTIVE",
            updatedByName: actorName,
            clientUpdatedAtMillis: now,
            updatedAt: firestore_1.FieldValue.serverTimestamp()
        });
    }
    if (loginIdLower) {
        await db.collection(COL_AUTH_CREDENTIALS).doc(loginIdLower).delete().catch(() => undefined);
    }
    await db.collection(COL_CLOUD_LOGIN_INDEX).doc(empIndexId).update({
        deleted: true,
        accountStatus: "INACTIVE",
        clientUpdatedAtMillis: now,
        updatedAt: firestore_1.FieldValue.serverTimestamp()
    }).catch(() => undefined);
    const formRef = db.collection(COL_USER_FORMS).doc(userId);
    const formSnap = await formRef.get();
    if (formSnap.exists) {
        await formRef.update({
            deleted: true,
            updatedByName: actorName,
            clientUpdatedAtMillis: now,
            updatedAt: firestore_1.FieldValue.serverTimestamp()
        });
    }
    await adminAuth.deleteUser(authUid).catch(() => undefined);
    return { success: true, userId, serverUpdatedAtMillis: now };
});
//# sourceMappingURL=index.js.map