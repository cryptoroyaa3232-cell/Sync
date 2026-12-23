"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { buildExtensionGrant } = require("../extensions");

const nowMs = 1_800_000_000_000;
const dateKey = "2027-01-15";
const weekKey = "2027-W03";
const endOfDayEpochMs = nowMs + 8 * 60 * 60 * 1000;

test("server grants a five-minute extension and computes all persisted fields", () => {
  const grant = buildExtensionGrant({
    packageId: "com.example.video",
    tier: "MIN_5",
    reason: "homework",
    nowMs,
    dateKey,
    weekKey,
    endOfDayEpochMs,
  });

  assert.equal(grant.extension.grantedAtEpochMs, nowMs);
  assert.equal(grant.extension.expiresAtEpochMs, nowMs + 5 * 60_000);
  assert.equal(grant.usedThisWeek.MIN_5, 1);
  assert.equal(JSON.parse(grant.activeExtensionsJson)[0].packageId, "com.example.video");
  assert.equal(JSON.parse(grant.oneTimeUsedJson)["com.example.video"], dateKey);
});

test("weekly quota is enforced using manager-configured limits", () => {
  assert.throws(() => buildExtensionGrant({
    existingState: {
      weekKey,
      weeklyLimits: { MIN_5: 1 },
      usedThisWeek: { MIN_5: 1 },
    },
    packageId: "com.example.video",
    tier: "MIN_5",
    nowMs,
    dateKey,
    weekKey,
    endOfDayEpochMs,
  }), /WEEKLY_QUOTA_EXHAUSTED/);
});

test("an app cannot receive more than one extension on the same date", () => {
  assert.throws(() => buildExtensionGrant({
    existingState: {
      weekKey,
      weeklyLimits: { MIN_5: 5 },
      usedThisWeek: {},
      oneTimeUsedJson: JSON.stringify({ "com.example.video": dateKey }),
    },
    packageId: "com.example.video",
    tier: "MIN_5",
    nowMs,
    dateKey,
    weekKey,
    endOfDayEpochMs,
  }), /ALREADY_USED_TODAY/);
});

test("unlimited-today expiry is bounded to the server's end of day", () => {
  const grant = buildExtensionGrant({
    packageId: "com.example.video",
    tier: "UNLIMITED_TODAY",
    nowMs,
    dateKey,
    weekKey,
    endOfDayEpochMs,
  });

  assert.equal(grant.extension.expiresAtEpochMs, endOfDayEpochMs);
});

test("week state never rolls backwards and stale extensions are pruned", () => {
  const grant = buildExtensionGrant({
    existingState: {
      weekKey: "2027-W04",
      weeklyLimits: { MIN_5: 5 },
      usedThisWeek: { MIN_5: 1 },
      activeExtensionsJson: JSON.stringify([
        { packageId: "com.example.old", tier: "MIN_5", expiresAtEpochMs: nowMs - 1 },
      ]),
    },
    packageId: "com.example.video",
    tier: "MIN_5",
    nowMs,
    dateKey,
    weekKey,
    endOfDayEpochMs,
  });

  assert.equal(grant.weekKey, "2027-W04");
  assert.equal(grant.usedThisWeek.MIN_5, 2);
  assert.equal(JSON.parse(grant.activeExtensionsJson).some((entry) => entry.packageId === "com.example.old"), false);
});

test("invalid package and tier values fail closed", () => {
  const base = { nowMs, dateKey, weekKey, endOfDayEpochMs, packageId: "com.example.video" };
  assert.throws(() => buildExtensionGrant({ ...base, tier: "ADMIN" }), /INVALID_EXTENSION_TIER/);
  assert.throws(() => buildExtensionGrant({ ...base, packageId: "../other", tier: "MIN_5" }), /INVALID_PACKAGE_ID/);
});
