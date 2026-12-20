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
exports.LEGACY_SHA_PREFIX = exports.HASH_PREFIX = exports.FIRESTORE_DATABASE_ID = void 0;
exports.normalizeLoginKey = normalizeLoginKey;
exports.normalizePersonName = normalizePersonName;
exports.normalizeMobile10 = normalizeMobile10;
exports.sanitizeIdToken = sanitizeIdToken;
exports.isValidCompanyId = isValidCompanyId;
exports.generateUniqueCompanyId = generateUniqueCompanyId;
exports.buildEmployeeAuthUid = buildEmployeeAuthUid;
exports.buildAdminAuthUid = buildAdminAuthUid;
exports.hashPasswordScrypt = hashPasswordScrypt;
exports.verifyPasswordHash = verifyPasswordHash;
exports.stripPlaintextSecretsFromUserPayload = stripPlaintextSecretsFromUserPayload;
exports.parseAllowedModules = parseAllowedModules;
exports.deriveAccessDigest = deriveAccessDigest;
exports.deriveAccessSecret = deriveAccessSecret;
const crypto = __importStar(require("node:crypto"));
exports.FIRESTORE_DATABASE_ID = "ai-studio-android-blackwor-761c5762-7dc3-469b-bb70-5847dda306df";
exports.HASH_PREFIX = "scrypt$";
exports.LEGACY_SHA_PREFIX = "sha256$";
function normalizeLoginKey(raw) {
    return String(raw ?? "")
        .trim()
        .toLowerCase()
        .replace(/\s+/g, "");
}
function normalizePersonName(raw) {
    return String(raw ?? "")
        .trim()
        .replace(/\s+/g, " ")
        .toLowerCase();
}
function normalizeMobile10(raw) {
    const digits = String(raw ?? "").replace(/\D/g, "");
    return digits.length >= 10 ? digits.slice(-10) : digits;
}
function sanitizeIdToken(raw, maxLen = 64) {
    return String(raw ?? "")
        .trim()
        .replace(/[^a-zA-Z0-9_-]/g, "")
        .slice(0, maxLen);
}
function isValidCompanyId(companyId) {
    return /^[A-Z0-9_-]{4,64}$/.test(companyId);
}
function generateUniqueCompanyId() {
    const hex = crypto.randomBytes(3).toString("hex").toUpperCase();
    return `BW-${hex}`;
}
function buildEmployeeAuthUid(companyId, userId) {
    const compToken = sanitizeIdToken(companyId.toUpperCase(), 24) || "COMP";
    const userToken = sanitizeIdToken(userId, 80) || crypto.randomUUID().replace(/-/g, "").slice(0, 20);
    return `bw_u_${compToken}_${userToken}`.slice(0, 128);
}
function buildAdminAuthUid(companyId) {
    const compToken = sanitizeIdToken(companyId.toUpperCase(), 24) || "COMP";
    return `bw_admin_${compToken}`.slice(0, 128);
}
function hashPasswordScrypt(rawPassword) {
    const clean = String(rawPassword ?? "").trim();
    if (clean.length < 4) {
        throw new Error("Password must be at least 4 characters.");
    }
    const salt = crypto.randomBytes(16);
    const derived = crypto.scryptSync(clean, salt, 32, { N: 16384, r: 8, p: 1 });
    return `${exports.HASH_PREFIX}${salt.toString("hex")}$${derived.toString("hex")}`;
}
function verifyPasswordHash(rawPassword, storedHash) {
    const clean = String(rawPassword ?? "").trim();
    const stored = String(storedHash ?? "").trim();
    if (!clean || !stored)
        return false;
    if (stored.startsWith(exports.HASH_PREFIX)) {
        const rest = stored.slice(exports.HASH_PREFIX.length);
        const parts = rest.split("$");
        if (parts.length !== 2)
            return false;
        const salt = Buffer.from(parts[0], "hex");
        const expected = Buffer.from(parts[1], "hex");
        if (salt.length === 0 || expected.length === 0)
            return false;
        const actual = crypto.scryptSync(clean, salt, expected.length, { N: 16384, r: 8, p: 1 });
        return actual.length === expected.length && crypto.timingSafeEqual(actual, expected);
    }
    if (stored.startsWith(exports.LEGACY_SHA_PREFIX)) {
        const rest = stored.slice(exports.LEGACY_SHA_PREFIX.length);
        const parts = rest.split("$");
        if (parts.length !== 2)
            return false;
        const salt = Buffer.from(parts[0], "hex");
        const expected = Buffer.from(parts[1], "hex");
        if (salt.length === 0 || expected.length === 0)
            return false;
        let current = crypto.createHash("sha256").update(salt).update(clean, "utf8").digest();
        for (let i = 1; i < 10000; i++) {
            current = crypto.createHash("sha256").update(salt).update(current).digest();
        }
        return current.length === expected.length && crypto.timingSafeEqual(current, expected);
    }
    return false;
}
function stripPlaintextSecretsFromUserPayload(payloadJson, sanitizedPasswordHash) {
    try {
        const obj = JSON.parse(payloadJson || "{}");
        if (typeof obj !== "object" || obj === null)
            return JSON.stringify({ passwordHash: sanitizedPasswordHash });
        // Enforce zero plain-text password storage in Firestore
        delete obj.password;
        delete obj.rawPassword;
        delete obj.plainPassword;
        obj.passwordHash = sanitizedPasswordHash;
        return JSON.stringify(obj);
    }
    catch {
        return JSON.stringify({ passwordHash: sanitizedPasswordHash });
    }
}
function parseAllowedModules(raw) {
    if (Array.isArray(raw)) {
        return raw.map((x) => String(x ?? "").trim()).filter(Boolean);
    }
    if (typeof raw === "string") {
        const trimmed = raw.trim();
        if (!trimmed)
            return [];
        if (trimmed === "ALL")
            return ["ALL"];
        return trimmed.split(",").map((x) => x.trim()).filter(Boolean);
    }
    return [];
}
function deriveAccessDigest(companyId, loginIdLower, rawPassword) {
    const secret = crypto
        .createHash("sha256")
        .update(`bw_cloud_link_v1|${companyId.trim().toUpperCase()}|${loginIdLower.trim().toLowerCase()}|${rawPassword.trim()}`, "utf8")
        .digest("hex");
    return crypto.createHash("sha256").update(secret, "utf8").digest("hex");
}
function deriveAccessSecret(companyId, loginIdLower, rawPassword) {
    return crypto
        .createHash("sha256")
        .update(`bw_cloud_link_v1|${companyId.trim().toUpperCase()}|${loginIdLower.trim().toLowerCase()}|${rawPassword.trim()}`, "utf8")
        .digest("hex");
}
//# sourceMappingURL=core.js.map