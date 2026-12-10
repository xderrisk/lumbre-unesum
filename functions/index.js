const { logger } = require("firebase-functions");
const { onRequest } = require("firebase-functions/https");
const { initializeApp } = require("firebase-admin/app");

initializeApp();

const DEVICE_PROVISION_SECRET =
  process.env.DEVICE_PROVISION_SECRET ||
  process.env.LOCAL_DEVICE_PROVISION_SECRET;

exports.deviceAuth = onRequest(
  { secrets: ["DEVICE_PROVISION_SECRET"] },
  async (req, res) => {
    if (req.method !== "POST") {
      return res.status(405).send("Method Not Allowed");
    }

    const { device_id, provision_secret } = req.body || {};

    if (!device_id || !provision_secret) {
      return res.status(400).send("Missing device_id or provision_secret");
    }

    if (provision_secret !== DEVICE_PROVISION_SECRET) {
      return res.status(401).send("Invalid provisioning secret");
    }

    const uid = `device_${device_id}`;
    const metaRef = admin.database().ref(`sensors/${uid}`);

    try {
      const snapshot = await metaRef.once("value");
      const meta = snapshot.val();

      if (meta && meta.blocked === true) {
        return res.status(403).send("Device is blocked");
      }

      if (!meta) {
        await metaRef.set({
          device_id: device_id,
          name: `Sensor ${device_id}`,
          status: false,
          created_at: admin.database.ServerValue.TIMESTAMP,
        });
      } else {
        await metaRef.update({
          last_seen: admin.database.ServerValue.TIMESTAMP,
        });
      }

      const customToken = await admin.auth().createCustomToken(uid);

      return res.status(200).json({ custom_token: customToken, uid: uid });
    } catch (error) {
      logger.error("Error in deviceAuth:", error);
      return res.status(500).send("Internal error");
    }
  },
);

exports.linkDevice = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    return res.status(405).send("Method Not Allowed");
  }

  const { device_id, user_id_token } = req.body || {};

  if (!device_id || !user_id_token) {
    return res.status(400).send("Missing device_id or user_id_token");
  }

  try {
    const decodedToken = await admin.auth().verifyIdToken(user_id_token);
    const userUid = decodedToken.uid;
    const deviceUid = `device_${device_id}`;

    const metaRef = admin.database().ref(`sensors/${deviceUid}`);
    const snapshot = await metaRef.once("value");
    const meta = snapshot.val();

    if (!meta) {
      return res.status(404).send("Device not registered");
    }

    if (meta.owner && meta.owner !== userUid) {
      return res.status(409).send("Device already linked to another user");
    }

    await admin
      .database()
      .ref(`user_devices/${userUid}/${deviceUid}`)
      .set(true);

    await metaRef.update({ owner: userUid, blocked: false });

    return res.status(200).json({ ok: true, device_uid: deviceUid });
  } catch (error) {
    logger.error("Error in linkDevice:", error);
    return res.status(401).send("Invalid token or internal error");
  }
});

exports.unlinkDevice = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    return res.status(405).send("Method Not Allowed");
  }

  const { device_id, user_id_token, delete_data = false } = req.body || {};

  if (!device_id || !user_id_token) {
    return res.status(400).send("Missing device_id or user_id_token");
  }

  try {
    const decodedToken = await admin.auth().verifyIdToken(user_id_token);
    const userUid = decodedToken.uid;
    const deviceUid = `device_${device_id}`;

    const metaRef = admin.database().ref(`sensors/${deviceUid}`);
    const snapshot = await metaRef.once("value");
    const meta = snapshot.val();

    if (!meta) {
      return res.status(404).send("Device does not exist");
    }

    if (meta.owner !== userUid) {
      return res.status(403).send("You are not the owner of this device");
    }

    await admin.database().ref(`user_devices/${userUid}/${deviceUid}`).remove();

    await metaRef.update({
      owner: null,
      blocked: true,
      unlinked_at: admin.database.ServerValue.TIMESTAMP,
    });

    if (delete_data) {
      await admin.database().ref(`device_data/${deviceUid}`).remove();
    }

    return res.status(200).json({ ok: true, device_uid: deviceUid });
  } catch (error) {
    logger.error("Error in unlinkDevice:", error);
    return res.status(401).send("Invalid token or internal error");
  }
});
