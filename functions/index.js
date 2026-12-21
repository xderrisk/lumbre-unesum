const { logger } = require("firebase-functions");
const { onRequest } = require("firebase-functions/v2/https");
const admin = require("firebase-admin");
const { getAuth } = require("firebase-admin/auth");

admin.initializeApp();
const auth = getAuth();

const DEVICE_PROVISION_SECRET =
  process.env.DEVICE_PROVISION_SECRET ||
  process.env.LOCAL_DEVICE_PROVISION_SECRET;

const normalizeMac = (value) => {
  const mac = String(value || "")
    .replace(/^device_/i, "")
    .toUpperCase()
    .replace(/[^0-9A-F]/g, "")
    .replace(/(.{2})(?=.)/g, "$1:");
  return /^([0-9A-F]{2}:){5}[0-9A-F]{2}$/.test(mac) ? mac : "";
};

exports.setAdminClaim = onRequest({ invoker: "private" }, async (req, res) => {
  const { email, admin: isAdmin } = req.body || {};
  if (!email) {
    return res.status(400).json({ error: "Missing email" });
  }
  try {
    const user = await auth.getUserByEmail(email);
    await auth.setCustomUserClaims(user.uid, { admin: isAdmin === true });
    return res.status(200).json({ ok: true, uid: user.uid });
  } catch (error) {
    logger.error("Error in setAdminClaim:", error);
    return res.status(500).json({ error: error.message });
  }
});

exports.createUser = onRequest({ invoker: "private" }, async (req, res) => {
  const { email, password } = req.body || {};
  if (!email || !password) {
    return res.status(400).json({ error: "Missing email or password" });
  }
  try {
    const user = await auth.createUser({ email, password });
    return res.status(200).json({ ok: true, uid: user.uid });
  } catch (error) {
    logger.error("Error in createUser:", error);
    return res.status(500).json({ error: error.message });
  }
});

exports.deviceAuth = onRequest(
  { secrets: ["DEVICE_PROVISION_SECRET"], invoker: "public" },
  async (req, res) => {
    if (req.method !== "POST") {
      return res.status(405).send("Method Not Allowed");
    }

    const { device_id, provision_secret } = req.body || {};
    const normalizedDeviceId = normalizeMac(device_id);

    if (!normalizedDeviceId || !provision_secret) {
      return res.status(400).send("Missing or invalid device_id or provision_secret");
    }

    if (provision_secret !== DEVICE_PROVISION_SECRET) {
      return res.status(401).send("Invalid provisioning secret");
    }

    const uid = `device_${normalizedDeviceId}`;
    const metaRef = admin.database().ref(`sensors/${uid}`);

    try {
      const snapshot = await metaRef.once("value");
      const meta = snapshot.val();

      if (!meta) {
        return res.status(404).send("Device not registered");
      }

      if (meta.blocked === true) {
        return res.status(403).send("Device is blocked");
      }

      await metaRef.update({
        last_seen: admin.database.ServerValue.TIMESTAMP,
      });

      const customToken = await admin.auth().createCustomToken(uid);

      return res.status(200).json({ custom_token: customToken, uid: uid });
    } catch (error) {
      logger.error("Error in deviceAuth:", error);
      return res.status(500).send("Internal error");
    }
  },
);

exports.linkDevice = onRequest({ invoker: "public" }, async (req, res) => {
  if (req.method !== "POST") {
    return res.status(405).send("Method Not Allowed");
  }

  const { device_id, user_id_token, name } = req.body || {};
  const normalizedDeviceId = normalizeMac(device_id);

  if (!normalizedDeviceId || !user_id_token) {
    return res.status(400).send("Missing or invalid device_id or user_id_token");
  }

  const requestedName = String(name || "").trim().slice(0, 60);

  try {
    const decodedToken = await admin.auth().verifyIdToken(user_id_token);
    if (decodedToken.admin !== true) {
      return res.status(403).send("Admin only");
    }
    const userUid = decodedToken.uid;
    const deviceUid = `device_${normalizedDeviceId}`;

    const metaRef = admin.database().ref(`sensors/${deviceUid}`);
    const snapshot = await metaRef.once("value");
    const meta = snapshot.val();

    if (meta && meta.owner && meta.owner !== userUid) {
      return res.status(409).send("Device already linked to another user");
    }

    const updates = {
      device_id: normalizedDeviceId,
      name: requestedName || meta?.name || `Sensor ${normalizedDeviceId}`,
      status: meta?.status === true,
      owner: userUid,
      blocked: false,
    };
    if (!meta?.created_at) {
      updates.created_at = admin.database.ServerValue.TIMESTAMP;
    }

    if (meta) {
      await metaRef.update(updates);
    } else {
      await metaRef.set(updates);
    }
    await admin.database().ref(`user_devices/${userUid}/${deviceUid}`).set(true);

    return res.status(200).json({ ok: true, device_uid: deviceUid });
  } catch (error) {
    logger.error("Error in linkDevice:", error);
    return res.status(401).send("Invalid token or internal error");
  }
});

exports.unlinkDevice = onRequest({ invoker: "public" }, async (req, res) => {
  if (req.method !== "POST") {
    return res.status(405).send("Method Not Allowed");
  }

  const { device_id, user_id_token } = req.body || {};
  const normalizedDeviceId = normalizeMac(device_id);

  if (!normalizedDeviceId || !user_id_token) {
    return res.status(400).send("Missing or invalid device_id or user_id_token");
  }

  try {
    const decodedToken = await admin.auth().verifyIdToken(user_id_token);
    if (decodedToken.admin !== true) {
      return res.status(403).send("Admin only");
    }
    const userUid = decodedToken.uid;
    const deviceUid = `device_${normalizedDeviceId}`;

    const metaRef = admin.database().ref(`sensors/${deviceUid}`);
    const snapshot = await metaRef.once("value");
    const meta = snapshot.val();

    if (!meta) {
      return res.status(404).send("Device does not exist");
    }

    if (meta.owner !== userUid) {
      return res.status(403).send("You are not the owner of this device");
    }

    await Promise.all([
      metaRef.remove(),
      admin.database().ref(`device_data/${deviceUid}`).remove(),
      admin.database().ref(`user_devices/${userUid}/${deviceUid}`).remove(),
      // Clean up grade/parallel and teacher assignments so orphaned rows
      // do not block later catalog deletions (the app also filters them).
      admin.database().ref(`assignments/${deviceUid}`).remove(),
      admin.database().ref(`docenteAssignments/${deviceUid}`).remove(),
    ]);

    return res.status(200).json({ ok: true, device_uid: deviceUid });
  } catch (error) {
    logger.error("Error in unlinkDevice:", error);
    return res.status(401).send("Invalid token or internal error");
  }
});
