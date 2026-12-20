import { test } from "node:test";
import * as assert from "node:assert/strict";
import {
  buildAdminAuthUid,
  buildEmployeeAuthUid,
  generateUniqueCompanyId,
  hashPasswordScrypt,
  isValidCompanyId,
  normalizeLoginKey,
  normalizeMobile10,
  stripPlaintextSecretsFromUserPayload,
  verifyPasswordHash
} from "./core.js";

test("Company ID generator creates valid unique BW-prefixed IDs", () => {
  const seen = new Set<string>();
  for (let i = 0; i < 120; i++) {
    const id = generateUniqueCompanyId();
    assert.equal(isValidCompanyId(id), true);
    assert.equal(id.startsWith("BW-"), true);
    seen.add(id);
  }
  assert.equal(seen.size, 120);
});

test("Password hashing and verification with scrypt rejects tampering and verifies matching passwords", () => {
  const hash = hashPasswordScrypt("bw4829");
  assert.equal(hash.startsWith("scrypt$"), true);
  assert.equal(hash.includes("bw4829"), false);
  assert.equal(verifyPasswordHash("bw4829", hash), true);
  assert.equal(verifyPasswordHash("bw9999", hash), false);
});

test("Plain-text passwords are stripped from Firestore User payloadJson", () => {
  const hash = hashPasswordScrypt("Secret99");
  const rawJson = JSON.stringify({
    id: "u_101",
    fullName: "Shridhar Shinde",
    password: "Secret99",
    rawPassword: "Secret99",
    plainPassword: "Secret99",
    loginId: "emp101"
  });
  const sanitized = stripPlaintextSecretsFromUserPayload(rawJson, hash);
  const parsed = JSON.parse(sanitized);
  assert.equal(parsed.password, undefined);
  assert.equal(parsed.rawPassword, undefined);
  assert.equal(parsed.plainPassword, undefined);
  assert.equal(parsed.passwordHash, hash);
  assert.equal(parsed.fullName, "Shridhar Shinde");
});

test("Auth UID builders produce unique stable Firebase UIDs for 1 Admin and 100 employees", () => {
  const companyId = "BW-AGRI01";
  const adminUid = buildAdminAuthUid(companyId);
  const uids = new Set<string>([adminUid]);
  for (let i = 1; i <= 105; i++) {
    const uid = buildEmployeeAuthUid(companyId, `user_${i}`);
    assert.equal(uid.length <= 128, true);
    uids.add(uid);
  }
  assert.equal(uids.size, 106);
  assert.equal(normalizeLoginKey("  Emp_101 "), "emp_101");
  assert.equal(normalizeMobile10("+91 98765-43210"), "9876543210");
});
