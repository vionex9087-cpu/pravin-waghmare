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
const node_test_1 = require("node:test");
const assert = __importStar(require("node:assert/strict"));
const core_js_1 = require("./core.js");
(0, node_test_1.test)("Company ID generator creates valid unique BW-prefixed IDs", () => {
    const seen = new Set();
    for (let i = 0; i < 120; i++) {
        const id = (0, core_js_1.generateUniqueCompanyId)();
        assert.equal((0, core_js_1.isValidCompanyId)(id), true);
        assert.equal(id.startsWith("BW-"), true);
        seen.add(id);
    }
    assert.equal(seen.size, 120);
});
(0, node_test_1.test)("Password hashing and verification with scrypt rejects tampering and verifies matching passwords", () => {
    const hash = (0, core_js_1.hashPasswordScrypt)("bw4829");
    assert.equal(hash.startsWith("scrypt$"), true);
    assert.equal(hash.includes("bw4829"), false);
    assert.equal((0, core_js_1.verifyPasswordHash)("bw4829", hash), true);
    assert.equal((0, core_js_1.verifyPasswordHash)("bw9999", hash), false);
});
(0, node_test_1.test)("Plain-text passwords are stripped from Firestore User payloadJson", () => {
    const hash = (0, core_js_1.hashPasswordScrypt)("Secret99");
    const rawJson = JSON.stringify({
        id: "u_101",
        fullName: "Shridhar Shinde",
        password: "Secret99",
        rawPassword: "Secret99",
        plainPassword: "Secret99",
        loginId: "emp101"
    });
    const sanitized = (0, core_js_1.stripPlaintextSecretsFromUserPayload)(rawJson, hash);
    const parsed = JSON.parse(sanitized);
    assert.equal(parsed.password, undefined);
    assert.equal(parsed.rawPassword, undefined);
    assert.equal(parsed.plainPassword, undefined);
    assert.equal(parsed.passwordHash, hash);
    assert.equal(parsed.fullName, "Shridhar Shinde");
});
(0, node_test_1.test)("Auth UID builders produce unique stable Firebase UIDs for 1 Admin and 100 employees", () => {
    const companyId = "BW-AGRI01";
    const adminUid = (0, core_js_1.buildAdminAuthUid)(companyId);
    const uids = new Set([adminUid]);
    for (let i = 1; i <= 105; i++) {
        const uid = (0, core_js_1.buildEmployeeAuthUid)(companyId, `user_${i}`);
        assert.equal(uid.length <= 128, true);
        uids.add(uid);
    }
    assert.equal(uids.size, 106);
    assert.equal((0, core_js_1.normalizeLoginKey)("  Emp_101 "), "emp_101");
    assert.equal((0, core_js_1.normalizeMobile10)("+91 98765-43210"), "9876543210");
});
//# sourceMappingURL=core.test.js.map