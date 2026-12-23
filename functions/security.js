const crypto = require("node:crypto");

function sha256Hex(value) {
  return crypto.createHash("sha256").update(value, "utf8").digest("hex");
}

function isPairingCode(value) {
  return typeof value === "string" && /^[0-9]{6}$/.test(value);
}

function isPairingSecret(value) {
  return typeof value === "string" && /^[a-f0-9]{64}$/i.test(value);
}

function safeHexEqual(left, right) {
  if (
    typeof left !== "string" ||
    typeof right !== "string" ||
    !/^[a-f0-9]{64}$/i.test(left) ||
    !/^[a-f0-9]{64}$/i.test(right)
  ) {
    return false;
  }

  const a = Buffer.from(left, "hex");
  const b = Buffer.from(right, "hex");
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

function nextRateLimitState(previous, nowMs, maxAttempts, windowMs) {
  const previousStart = Number(previous?.windowStartedAtMs);
  const previousCount = Number(previous?.attempts);
  const hasValidAnchor =
    Number.isFinite(previousStart) &&
    previousStart > 0 &&
    Number.isSafeInteger(previousCount);
  // A backwards server-clock adjustment must not reset an active abuse window.
  // Keep the previous anchor and attempt count until wall time catches up.
  const clockRolledBack = hasValidAnchor && nowMs < previousStart;
  const windowIsActive =
    hasValidAnchor &&
    (clockRolledBack || nowMs - previousStart < windowMs);

  const windowStartedAtMs = windowIsActive ? previousStart : nowMs;
  const attempts = windowIsActive ? Math.max(0, previousCount) : 0;

  if (attempts >= maxAttempts) {
    return {
      allowed: false,
      windowStartedAtMs,
      attempts,
    };
  }

  return {
    allowed: true,
    windowStartedAtMs,
    attempts: attempts + 1,
  };
}

module.exports = {
  isPairingCode,
  isPairingSecret,
  nextRateLimitState,
  safeHexEqual,
  sha256Hex,
};
