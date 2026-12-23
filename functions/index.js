const crypto = require("node:crypto");
const { initializeApp } = require("firebase-admin/app");
const {
  FieldValue,
  Timestamp,
  getFirestore,
} = require("firebase-admin/firestore");
const { HttpsError, onCall } = require("firebase-functions/v2/https");
const logger = require("firebase-functions/logger");
const {
  isPairingCode,
  isPairingSecret,
  nextRateLimitState,
  safeHexEqual,
  sha256Hex,
} = require("./security");

initializeApp();

// Keep this aligned with firebase.json, app/src/main/res/values/firebase_applet_config.xml,
// and FirebaseFirestore.getInstance(databaseId) in the Android client.
const FIRESTORE_DATABASE_ID =
  "ai-studio-android-sync-a8fc4c6b-918a-4d47-a37d-95965b2bb026";
const REGION = "us-central1";
const PAIRING_TTL_MS = 5 * 60 * 1000;
const RATE_LIMIT_COLLECTION = "pairingRateLimits";
const TOKEN_COLLECTION = "pairingTokens";
const HOUSEHOLD_COLLECTION = "households";
const MAX_CREATE_ATTEMPTS_PER_HOUR = 6;
const MAX_REDEEM_ATTEMPTS_PER_WINDOW = 5;
const REDEEM_WINDOW_MS = 10 * 60 * 1000;
const RATE_LIMIT_RETENTION_MS = 24 * 60 * 60 * 1000;

const db = getFirestore(FIRESTORE_DATABASE_ID);

function requireUid(request) {
  const uid = request.auth?.uid;
  if (typeof uid !== "string" || uid.length < 1 || uid.length > 128) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  return uid;
}

function readBoundedString(value, minLength, maxLength) {
  if (typeof value !== "string") return null;
  const cleaned = value.trim();
  return cleaned.length >= minLength && cleaned.length <= maxLength
    ? cleaned
    : null;
}

function safeDocumentId(value) {
  return (
    typeof value === "string" &&
    value.length >= 1 &&
    value.length <= 128 &&
    /^[a-zA-Z0-9_.-]+$/.test(value)
  );
}

function getClientIp(request) {
  const ip = request.rawRequest?.ip;
  return typeof ip === "string" && ip.length > 0 ? ip : null;
}

/**
 * Store only hashes of account/IP identifiers; never persist raw IP addresses.
 * A separate transaction ensures failed code guesses still consume an attempt.
 */
async function consumeRateLimit(request, uid, action, maxAttempts, windowMs) {
  const now = Date.now();
  const identifiers = [
    { type: "uid", value: uid },
  ];
  const ip = getClientIp(request);
  if (ip) identifiers.push({ type: "ip", value: ip });

  const refs = identifiers.map(({ type, value }) =>
    db.collection(RATE_LIMIT_COLLECTION)
      .doc(sha256Hex(`${action}:${type}:${value}`))
  );

  await db.runTransaction(async (transaction) => {
    const snapshots = await Promise.all(refs.map((ref) => transaction.get(ref)));
    const states = snapshots.map((snapshot) =>
      nextRateLimitState(snapshot.exists ? snapshot.data() : null, now, maxAttempts, windowMs)
    );

    if (states.some((state) => !state.allowed)) {
      throw new HttpsError(
        "resource-exhausted",
        "Too many attempts. Try again later."
      );
    }

    refs.forEach((ref, index) => {
      const state = states[index];
      transaction.set(ref, {
        action,
        windowStartedAtMs: state.windowStartedAtMs,
        attempts: state.attempts,
        updatedAt: Timestamp.fromMillis(now),
        expireAt: Timestamp.fromMillis(now + RATE_LIMIT_RETENTION_MS),
      });
    });
  });
}

function genericInvalidInvite() {
  return new HttpsError(
    "failed-precondition",
    "INVALID_OR_EXPIRED_INVITE"
  );
}

exports.createHouseholdPairingToken = onCall(
  {
    region: REGION,
    enforceAppCheck: true,
    timeoutSeconds: 15,
    memory: "256MiB",
  },
  async (request) => {
    const uid = requireUid(request);
    const householdId = readBoundedString(request.data?.householdId, 1, 128);
    const householdName = readBoundedString(request.data?.householdName, 0, 80) || "Focus Group";
    const requestedRole = request.data?.defaultRole;
    const defaultRole = requestedRole === "MANAGER" ? "MANAGER" : requestedRole === "MEMBER" ? "MEMBER" : null;

    if (!householdId || !safeDocumentId(householdId) || !defaultRole) {
      throw new HttpsError("invalid-argument", "Invalid invitation settings.");
    }

    await consumeRateLimit(
      request,
      uid,
      "create",
      MAX_CREATE_ATTEMPTS_PER_HOUR,
      60 * 60 * 1000
    );

    const householdRef = db.collection(HOUSEHOLD_COLLECTION).doc(householdId);
    const expiresAtEpochMs = Date.now() + PAIRING_TTL_MS;
    const secret = crypto.randomBytes(32).toString("hex");
    const secretHash = sha256Hex(secret);
    const normalizedName = householdName.trim().slice(0, 80) || "Focus Group";

    let chosenCode = null;
    await db.runTransaction(async (transaction) => {
      const householdSnapshot = await transaction.get(householdRef);
      if (!householdSnapshot.exists) {
        throw new HttpsError("not-found", "Household not found.");
      }

      const managers = householdSnapshot.get("managerUids");
      const members = householdSnapshot.get("memberUids");
      if (
        !Array.isArray(managers) ||
        !managers.includes(uid) ||
        !Array.isArray(members) ||
        !members.includes(uid)
      ) {
        throw new HttpsError("permission-denied", "Only a household manager can create an invitation.");
      }

      for (let attempt = 0; attempt < 12; attempt += 1) {
        const candidate = String(crypto.randomInt(100000, 1000000));
        const tokenRef = db.collection(TOKEN_COLLECTION).doc(candidate);
        const tokenSnapshot = await transaction.get(tokenRef);
        if (tokenSnapshot.exists) continue;

        transaction.create(tokenRef, {
          householdId,
          householdName: normalizedName,
          createdByUid: uid,
          defaultRole,
          secretHash,
          expiresAtEpochMs,
          expireAt: Timestamp.fromMillis(expiresAtEpochMs),
          used: false,
          usedByUid: "",
          usedByDeviceId: "",
          createdAt: FieldValue.serverTimestamp(),
        });
        chosenCode = candidate;
        break;
      }

      if (!chosenCode) {
        throw new HttpsError("resource-exhausted", "Could not allocate an invitation code. Try again.");
      }
    });

    logger.info("Household invitation created", {
      householdId,
      createdByUid: uid,
      defaultRole,
      expiresAtEpochMs,
    });

    return {
      code: chosenCode,
      secret,
      householdId,
      householdName: normalizedName,
      createdByUid: uid,
      defaultRole,
      expiresAtEpochMs,
      used: false,
    };
  }
);

exports.revokeHouseholdPairingToken = onCall(
  {
    region: REGION,
    enforceAppCheck: true,
    timeoutSeconds: 15,
    memory: "256MiB",
  },
  async (request) => {
    const uid = requireUid(request);
    const code = request.data?.code;
    if (!isPairingCode(code)) {
      throw new HttpsError("invalid-argument", "Invalid invitation code.");
    }

    const tokenRef = db.collection(TOKEN_COLLECTION).doc(code);
    await db.runTransaction(async (transaction) => {
      const tokenSnapshot = await transaction.get(tokenRef);
      if (!tokenSnapshot.exists) return;

      const token = tokenSnapshot.data();
      const householdRef = db.collection(HOUSEHOLD_COLLECTION).doc(token.householdId);
      const householdSnapshot = await transaction.get(householdRef);
      const managers = householdSnapshot.exists ? householdSnapshot.get("managerUids") : [];
      const authorized =
        token.createdByUid === uid ||
        (Array.isArray(managers) && managers.includes(uid));

      if (!authorized) {
        throw new HttpsError("permission-denied", "You cannot revoke this invitation.");
      }

      transaction.delete(tokenRef);
    });

    return { revoked: true };
  }
);

function getTimePartsInZone(now, timeZone) {
  const formatter = new Intl.DateTimeFormat("en-US", {
    timeZone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hourCycle: "h23",
  });
  const result = {};
  for (const part of formatter.formatToParts(now)) {
    if (part.type !== "literal") result[part.type] = Number(part.value);
  }
  return result;
}

function zonedDateTimeToEpoch(parts, timeZone) {
  const targetWall = Date.UTC(
    parts.year,
    parts.month - 1,
    parts.day,
    parts.hour || 0,
    parts.minute || 0,
    parts.second || 0,
    parts.millisecond || 0
  );
  let guess = targetWall;
  for (let attempt = 0; attempt < 4; attempt += 1) {
    const actual = getTimePartsInZone(new Date(guess), timeZone);
    const actualWall = Date.UTC(
      actual.year,
      actual.month - 1,
      actual.day,
      actual.hour,
      actual.minute,
      actual.second,
      parts.millisecond || 0
    );
    const delta = targetWall - actualWall;
    if (delta === 0) break;
    guess += delta;
  }
  return guess;
}

function getCalendarKeys(now, timeZone) {
  const local = getTimePartsInZone(now, timeZone);
  const dateKey = [
    String(local.year).padStart(4, "0"),
    String(local.month).padStart(2, "0"),
    String(local.day).padStart(2, "0"),
  ].join("-");
  const dayMs = 24 * 60 * 60 * 1000;
  const localDay = Date.UTC(local.year, local.month - 1, local.day);
  const jan1 = Date.UTC(local.year, 0, 1);
  // Kotlin Calendar firstDayOfWeek=SATURDAY, minimalDaysInFirstWeek=1.
  const daysBackToSaturday = (new Date(jan1).getUTCDay() + 1) % 7;
  const firstWeekSaturday = jan1 - daysBackToSaturday * dayMs;
  const weekNumber = Math.floor((localDay - firstWeekSaturday) / (7 * dayMs)) + 1;
  const weekKey = `${String(local.year).padStart(4, "0")}-W${String(weekNumber).padStart(2, "0")}`;
  const endOfDayEpochMs = zonedDateTimeToEpoch({
    year: local.year,
    month: local.month,
    day: local.day + 1,
    hour: 0,
    minute: 0,
    second: 0,
    millisecond: 0,
  }, timeZone) - 1;
  return { dateKey, weekKey, endOfDayEpochMs };
}

exports.grantHouseholdExtension = onCall(
  {
    region: REGION,
    enforceAppCheck: true,
    timeoutSeconds: 20,
    memory: "256MiB",
  },
  async (request) => {
    const uid = requireUid(request);
    const householdId = readBoundedString(request.data?.householdId, 1, 128);
    const deviceId = readBoundedString(request.data?.deviceId, 1, 128);
    const packageId = readBoundedString(request.data?.packageId, 1, 150);
    const tier = request.data?.tier;
    const reason = typeof request.data?.reason === "string"
      ? request.data.reason.trim().slice(0, 200)
      : "";
    const requestedTimeZone = readBoundedString(request.data?.timeZone, 1, 80) || "UTC";

    if (
      !householdId ||
      !safeDocumentId(householdId) ||
      !deviceId ||
      !safeDocumentId(deviceId) ||
      !packageId ||
      !/^[a-zA-Z0-9_.]+$/.test(packageId)
    ) {
      throw new HttpsError("invalid-argument", "Invalid extension request.");
    }

    let timeZone = requestedTimeZone;
    try {
      new Intl.DateTimeFormat("en-US", { timeZone }).format(new Date());
    } catch {
      timeZone = "UTC";
    }
    const now = new Date();
    const { dateKey, weekKey, endOfDayEpochMs } = getCalendarKeys(now, timeZone);
    const householdRef = db.collection(HOUSEHOLD_COLLECTION).doc(householdId);
    const deviceRef = householdRef.collection("devices").doc(deviceId);
    const stateRef = householdRef.collection("extensionState").doc("current");

    let grant;
    await db.runTransaction(async (transaction) => {
      const [householdSnapshot, deviceSnapshot, stateSnapshot] = await Promise.all([
        transaction.get(householdRef),
        transaction.get(deviceRef),
        transaction.get(stateRef),
      ]);
      if (!householdSnapshot.exists || !Array.isArray(householdSnapshot.get("memberUids")) ||
          !householdSnapshot.get("memberUids").includes(uid)) {
        throw new HttpsError("permission-denied", "Household membership is required.");
      }
      if (
        !deviceSnapshot.exists ||
        deviceSnapshot.get("ownerUid") !== uid ||
        deviceSnapshot.get("status") === "REVOKED" ||
        deviceSnapshot.get("revoked") === true
      ) {
        throw new HttpsError("permission-denied", "The active device must belong to the caller.");
      }

      try {
        grant = buildExtensionGrant({
          existingState: stateSnapshot.exists ? stateSnapshot.data() : {},
          packageId,
          tier,
          reason,
          nowMs: now.getTime(),
          dateKey,
          weekKey,
          endOfDayEpochMs,
        });
      } catch (error) {
        const message = String(error?.message || "INVALID_EXTENSION_REQUEST");
        if (message === "WEEKLY_QUOTA_EXHAUSTED" || message === "ALREADY_USED_TODAY") {
          throw new HttpsError("failed-precondition", message);
        }
        throw new HttpsError("invalid-argument", message);
      }

      transaction.set(stateRef, {
        weekKey: grant.weekKey,
        weeklyLimits: grant.weeklyLimits,
        lastEditedEpochMs: grant.lastEditedEpochMs,
        usedThisWeek: grant.usedThisWeek,
        activeExtensionsJson: grant.activeExtensionsJson,
        oneTimeUsedJson: grant.oneTimeUsedJson,
        updatedAt: FieldValue.serverTimestamp(),
      });
    });

    logger.info("Household extension granted", {
      householdId,
      deviceId,
      actorUid: uid,
      packageId,
      tier,
      expiresAtEpochMs: grant.extension.expiresAtEpochMs,
    });

    return {
      success: true,
      extension: grant.extension,
      weekKey: grant.weekKey,
      state: {
        weekKey: grant.weekKey,
        weeklyLimits: grant.weeklyLimits,
        lastEditedEpochMs: grant.lastEditedEpochMs,
        usedThisWeek: grant.usedThisWeek,
        activeExtensionsJson: grant.activeExtensionsJson,
        oneTimeUsedJson: grant.oneTimeUsedJson,
      },
    };
  }
);

exports.redeemHouseholdPairingToken = onCall(
  {
    region: REGION,
    enforceAppCheck: true,
    timeoutSeconds: 20,
    memory: "256MiB",
  },
  async (request) => {
    const uid = requireUid(request);
    const code = request.data?.code;
    const secret = request.data?.secret;

    if (!isPairingCode(code) || !isPairingSecret(secret)) {
      throw genericInvalidInvite();
    }

    await consumeRateLimit(
      request,
      uid,
      "redeem",
      MAX_REDEEM_ATTEMPTS_PER_WINDOW,
      REDEEM_WINDOW_MS
    );

    const tokenRef = db.collection(TOKEN_COLLECTION).doc(code);
    const result = await db.runTransaction(async (transaction) => {
      const tokenSnapshot = await transaction.get(tokenRef);
      if (!tokenSnapshot.exists) throw genericInvalidInvite();

      const token = tokenSnapshot.data();
      const now = Date.now();
      if (
        token.used !== false ||
        !Number.isSafeInteger(token.expiresAtEpochMs) ||
        token.expiresAtEpochMs <= now ||
        !safeHexEqual(token.secretHash, sha256Hex(secret))
      ) {
        throw genericInvalidInvite();
      }

      const householdId = token.householdId;
      if (!safeDocumentId(householdId)) throw genericInvalidInvite();

      const householdRef = db.collection(HOUSEHOLD_COLLECTION).doc(householdId);
      const householdSnapshot = await transaction.get(householdRef);
      if (!householdSnapshot.exists) throw genericInvalidInvite();

      const assignedRole =
        token.defaultRole === "MANAGER" ? "MANAGER" :
        token.defaultRole === "MEMBER" ? "MEMBER" : null;
      if (!assignedRole) throw genericInvalidInvite();

      transaction.update(tokenRef, {
        used: true,
        usedByUid: uid,
        usedAt: FieldValue.serverTimestamp(),
      });

      const householdUpdates = {
        memberUids: FieldValue.arrayUnion(uid),
        updatedAt: FieldValue.serverTimestamp(),
      };
      if (assignedRole === "MANAGER") {
        householdUpdates.managerUids = FieldValue.arrayUnion(uid);
      }
      transaction.update(householdRef, householdUpdates);

      return {
        householdId,
        householdName: readBoundedString(token.householdName, 1, 80) || "Focus Group",
        assignedRole,
      };
    });

    logger.info("Household invitation redeemed", {
      householdId: result.householdId,
      joinedByUid: uid,
      assignedRole: result.assignedRole,
    });

    return result;
  }
);
