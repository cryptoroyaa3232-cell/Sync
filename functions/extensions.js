"use strict";

const EXTENSION_TIERS = Object.freeze({
  MIN_5: Object.freeze({ durationMinutes: 5, defaultWeeklyQuota: 5 }),
  MIN_10: Object.freeze({ durationMinutes: 10, defaultWeeklyQuota: 3 }),
  MIN_30: Object.freeze({ durationMinutes: 30, defaultWeeklyQuota: 2 }),
  HOUR_1: Object.freeze({ durationMinutes: 60, defaultWeeklyQuota: 1 }),
  UNLIMITED_TODAY: Object.freeze({ durationMinutes: -1, defaultWeeklyQuota: 1 }),
});

function parseJsonObject(raw) {
  if (typeof raw !== "string" || raw.length === 0) return {};
  try {
    const value = JSON.parse(raw);
    return value && typeof value === "object" && !Array.isArray(value) ? value : {};
  } catch {
    return {};
  }
}

function parseJsonArray(raw) {
  if (typeof raw !== "string" || raw.length === 0) return [];
  try {
    const value = JSON.parse(raw);
    return Array.isArray(value) ? value : [];
  } catch {
    return [];
  }
}

/**
 * Produces a server-authoritative extension grant from the existing Firestore state.
 * Client input can request a tier/reason, but cannot provide the expiry, quota counters,
 * one-time-use map, weekly limits, or persisted active-extension record.
 */
function buildExtensionGrant({
  existingState = {},
  packageId,
  tier,
  reason = "",
  nowMs,
  dateKey,
  weekKey,
  endOfDayEpochMs,
}) {
  if (typeof packageId !== "string" || !/^[a-zA-Z0-9_.]+$/.test(packageId) || packageId.length > 150) {
    throw new Error("INVALID_PACKAGE_ID");
  }
  const definition = EXTENSION_TIERS[tier];
  if (!definition) throw new Error("INVALID_EXTENSION_TIER");
  if (
    !Number.isSafeInteger(nowMs) ||
    !Number.isSafeInteger(endOfDayEpochMs) ||
    typeof dateKey !== "string" ||
    !/^\d{4}-\d{2}-\d{2}$/.test(dateKey) ||
    typeof weekKey !== "string" ||
    !/^\d{4}-W\d{2}$/.test(weekKey)
  ) {
    throw new Error("INVALID_SERVER_CLOCK");
  }

  const storedWeek = typeof existingState.weekKey === "string" ? existingState.weekKey : "";
  // Never move the shared week backwards on clock rollback.
  const effectiveWeekKey = storedWeek > weekKey ? storedWeek : weekKey;
  const config = existingState.weeklyLimits && typeof existingState.weeklyLimits === "object"
    ? existingState.weeklyLimits
    : {};
  const usedSource = effectiveWeekKey === storedWeek
    ? (existingState.usedThisWeek || {})
    : {};
  const usedThisWeek = {};
  for (const [name, count] of Object.entries(usedSource)) {
    if (Number.isSafeInteger(count) && count > 0) {
      usedThisWeek[name] = Math.min(count, 500);
    }
  }

  const configuredLimit = config[tier] === undefined
    ? definition.defaultWeeklyQuota
    : config[tier];
  const weeklyLimit = Number.isSafeInteger(configuredLimit)
    ? Math.max(0, Math.min(configuredLimit, 50))
    : definition.defaultWeeklyQuota;
  const usedCount = usedThisWeek[tier] || 0;
  if (usedCount >= weeklyLimit) throw new Error("WEEKLY_QUOTA_EXHAUSTED");

  const oneTimeUsed = parseJsonObject(existingState.oneTimeUsedJson);
  if (oneTimeUsed[packageId] === dateKey) throw new Error("ALREADY_USED_TODAY");

  const active = parseJsonArray(existingState.activeExtensionsJson)
    .filter((entry) => {
      if (!entry || typeof entry !== "object") return false;
      const expiry = Number(entry.expiresAtEpochMs);
      if (!Number.isSafeInteger(expiry) || expiry <= nowMs) return false;
      if (entry.tier === "UNLIMITED_TODAY" && entry.dateKey !== dateKey) return false;
      return true;
    });

  const expiresAtEpochMs = definition.durationMinutes < 0
    ? endOfDayEpochMs
    : nowMs + definition.durationMinutes * 60_000;
  const extension = {
    packageId,
    tier,
    grantedAtEpochMs: nowMs,
    expiresAtEpochMs,
    dateKey,
    reason: typeof reason === "string" ? reason.trim().slice(0, 200) : "",
  };

  const nextActive = active.filter((entry) => entry.packageId !== packageId);
  nextActive.push(extension);
  usedThisWeek[tier] = usedCount + 1;
  const nextOneTimeUsed = Object.fromEntries(
    Object.entries(oneTimeUsed).filter(([, key]) => typeof key === "string" && key >= dateKey)
  );
  nextOneTimeUsed[packageId] = dateKey;

  return {
    weekKey: effectiveWeekKey,
    weeklyLimits: Object.fromEntries(
      Object.entries(EXTENSION_TIERS).map(([name, value]) => [
        name,
        Number.isSafeInteger(config[name])
          ? Math.max(0, Math.min(config[name], 50))
          : value.defaultWeeklyQuota,
      ])
    ),
    lastEditedEpochMs: Number.isSafeInteger(existingState.lastEditedEpochMs)
      ? Math.max(0, existingState.lastEditedEpochMs)
      : 0,
    usedThisWeek,
    activeExtensionsJson: JSON.stringify(nextActive.slice(-100)),
    oneTimeUsedJson: JSON.stringify(nextOneTimeUsed),
    extension,
  };
}

module.exports = {
  EXTENSION_TIERS,
  buildExtensionGrant,
  parseJsonArray,
  parseJsonObject,
};
