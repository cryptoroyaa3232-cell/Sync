const test = require("node:test");
const assert = require("node:assert/strict");
const {
  isPairingCode,
  isPairingSecret,
  nextRateLimitState,
  safeHexEqual,
  sha256Hex,
} = require("../security");

test("pairing codes accept exactly six ASCII digits", () => {
  assert.equal(isPairingCode("123456"), true);
  assert.equal(isPairingCode("12345"), false);
  assert.equal(isPairingCode("1234567"), false);
  assert.equal(isPairingCode("１２３４５６"), false);
  assert.equal(isPairingCode("12a456"), false);
});

test("pairing secrets require 256-bit hex", () => {
  const secret = "a".repeat(64);
  assert.equal(isPairingSecret(secret), true);
  assert.equal(isPairingSecret(secret.toUpperCase()), true);
  assert.equal(isPairingSecret("a".repeat(63)), false);
  assert.equal(isPairingSecret("a".repeat(65)), false);
  assert.equal(isPairingSecret("z".repeat(64)), false);
});

test("secret verification is exact and malformed hashes fail closed", () => {
  const hash = sha256Hex("secret-value");
  assert.equal(safeHexEqual(hash, sha256Hex("secret-value")), true);
  assert.equal(safeHexEqual(hash, sha256Hex("different-value")), false);
  assert.equal(safeHexEqual(hash, "not-a-hash"), false);
  assert.equal(safeHexEqual(null, hash), false);
});

test("rate limit allows the configured number of attempts then blocks", () => {
  const now = 1_800_000_000_000;
  let state = null;

  for (let attempt = 1; attempt <= 5; attempt += 1) {
    state = nextRateLimitState(state, now, 5, 600_000);
    assert.equal(state.allowed, true);
    assert.equal(state.attempts, attempt);
  }

  const blocked = nextRateLimitState(state, now + 1, 5, 600_000);
  assert.equal(blocked.allowed, false);
  assert.equal(blocked.attempts, 5);
});

test("rate limit resets after the window but never resets on clock rollback", () => {
  const now = 1_800_000_000_000;
  const previous = { windowStartedAtMs: now - 600_000, attempts: 99 };
  const reset = nextRateLimitState(previous, now, 5, 600_000);
  assert.equal(reset.allowed, true);
  assert.equal(reset.attempts, 1);
  assert.equal(reset.windowStartedAtMs, now);

  const rollback = nextRateLimitState(
    { windowStartedAtMs: now + 10_000, attempts: 5 },
    now,
    5,
    600_000
  );
  assert.equal(rollback.allowed, false);
  assert.equal(rollback.attempts, 5);
  assert.equal(rollback.windowStartedAtMs, now + 10_000);
});
