import * as crypto from "node:crypto";

export const FIRESTORE_DATABASE_ID = "ai-studio-android-blackwor-761c5762-7dc3-469b-bb70-5847dda306df";
export const HASH_PREFIX = "scrypt$";
export const LEGACY_SHA_PREFIX = "sha256$";

export function normalizeLoginKey(raw: string): string {
  return String(raw ?? "")
    .trim()
    .toLowerCase()
    .replace(/\s+/g, "");
}

export function normalizePersonName(raw: string): string {
  return String(raw ?? "")
    .trim()
    .replace(/\s+/g, " ")
    .toLowerCase();
}

export function normalizeMobile10(raw: string): string {
  const digits = String(raw ?? "").replace(/\D/g, "");
  return digits.length >= 10 ? digits.slice(-10) : digits;
}

export function sanitizeIdToken(raw: string, maxLen = 64): string {
  return String(raw ?? "")
    .trim()
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, maxLen);
}

export function isValidCompanyId(companyId: string): boolean {
  return /^[A-Z0-9_-]{4,64}$/.test(companyId);
}

export function generateUniqueCompanyId(): string {
  const hex = crypto.randomBytes(3).toString("hex").toUpperCase();
  return `BW-${hex}`;
}

export function buildEmployeeAuthUid(companyId: string, userId: string): string {
  const compToken = sanitizeIdToken(companyId.toUpperCase(), 24) || "COMP";
  const userToken = sanitizeIdToken(userId, 80) || crypto.randomUUID().replace(/-/g, "").slice(0, 20);
  return `bw_u_${compToken}_${userToken}`.slice(0, 128);
}

export function buildAdminAuthUid(companyId: string): string {
  const compToken = sanitizeIdToken(companyId.toUpperCase(), 24) || "COMP";
  return `bw_admin_${compToken}`.slice(0, 128);
}

export function hashPasswordScrypt(rawPassword: string): string {
  const clean = String(rawPassword ?? "").trim();
  if (clean.length < 4) {
    throw new Error("Password must be at least 4 characters.");
  }
  const salt = crypto.randomBytes(16);
  const derived = crypto.scryptSync(clean, salt, 32, { N: 16384, r: 8, p: 1 });
  return `${HASH_PREFIX}${salt.toString("hex")}$${derived.toString("hex")}`;
}

export function verifyPasswordHash(rawPassword: string, storedHash: string): boolean {
  const clean = String(rawPassword ?? "").trim();
  const stored = String(storedHash ?? "").trim();
  if (!clean || !stored) return false;

  if (stored.startsWith(HASH_PREFIX)) {
    const rest = stored.slice(HASH_PREFIX.length);
    const parts = rest.split("$");
    if (parts.length !== 2) return false;
    const salt = Buffer.from(parts[0], "hex");
    const expected = Buffer.from(parts[1], "hex");
    if (salt.length === 0 || expected.length === 0) return false;
    const actual = crypto.scryptSync(clean, salt, expected.length, { N: 16384, r: 8, p: 1 });
    return actual.length === expected.length && crypto.timingSafeEqual(actual, expected);
  }

  if (stored.startsWith(LEGACY_SHA_PREFIX)) {
    const rest = stored.slice(LEGACY_SHA_PREFIX.length);
    const parts = rest.split("$");
    if (parts.length !== 2) return false;
    const salt = Buffer.from(parts[0], "hex");
    const expected = Buffer.from(parts[1], "hex");
    if (salt.length === 0 || expected.length === 0) return false;
    let current = crypto.createHash("sha256").update(salt).update(clean, "utf8").digest();
    for (let i = 1; i < 10000; i++) {
      current = crypto.createHash("sha256").update(salt).update(current).digest();
    }
    return current.length === expected.length && crypto.timingSafeEqual(current, expected);
  }

  return false;
}

export function stripPlaintextSecretsFromUserPayload(payloadJson: string, sanitizedPasswordHash: string): string {
  try {
    const obj = JSON.parse(payloadJson || "{}");
    if (typeof obj !== "object" || obj === null) return JSON.stringify({ passwordHash: sanitizedPasswordHash });
    // Enforce zero plain-text password storage in Firestore
    delete obj.password;
    delete obj.rawPassword;
    delete obj.plainPassword;
    obj.passwordHash = sanitizedPasswordHash;
    return JSON.stringify(obj);
  } catch {
    return JSON.stringify({ passwordHash: sanitizedPasswordHash });
  }
}

export function parseAllowedModules(raw: unknown): string[] {
  if (Array.isArray(raw)) {
    return raw.map((x) => String(x ?? "").trim()).filter(Boolean);
  }
  if (typeof raw === "string") {
    const trimmed = raw.trim();
    if (!trimmed) return [];
    if (trimmed === "ALL") return ["ALL"];
    return trimmed.split(",").map((x) => x.trim()).filter(Boolean);
  }
  return [];
}

export function deriveAccessDigest(companyId: string, loginIdLower: string, rawPassword: string): string {
  const secret = crypto
    .createHash("sha256")
    .update(`bw_cloud_link_v1|${companyId.trim().toUpperCase()}|${loginIdLower.trim().toLowerCase()}|${rawPassword.trim()}`, "utf8")
    .digest("hex");
  return crypto.createHash("sha256").update(secret, "utf8").digest("hex");
}

export function deriveAccessSecret(companyId: string, loginIdLower: string, rawPassword: string): string {
  return crypto
    .createHash("sha256")
    .update(`bw_cloud_link_v1|${companyId.trim().toUpperCase()}|${loginIdLower.trim().toLowerCase()}|${rawPassword.trim()}`, "utf8")
    .digest("hex");
}
