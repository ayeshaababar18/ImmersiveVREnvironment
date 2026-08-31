require("dotenv").config();

const express = require("express");
const cors = require("cors");
const admin = require("firebase-admin");
const { RtcTokenBuilder, RtcRole } = require("agora-token");

const firebaseCredential = process.env.FIREBASE_SERVICE_ACCOUNT_JSON
  ? admin.credential.cert(JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON))
  : admin.credential.applicationDefault();

admin.initializeApp({
  credential: firebaseCredential,
  databaseURL: process.env.FIREBASE_DATABASE_URL
});

const app = express();
app.disable("x-powered-by");
app.use(cors({ origin: false }));
app.use(express.json({ limit: "10kb" }));

function fail(res, status, message) {
  return res.status(status).json({ error: message });
}

app.get("/health", (req, res) => res.json({ ok: true }));

app.post("/issueAgoraToken", async (req, res) => {
  try {
    const authorization = req.get("authorization") || "";
    if (!authorization.startsWith("Bearer ")) {
      return fail(res, 401, "Firebase sign-in required");
    }

    const idToken = authorization.substring("Bearer ".length).trim();
    const decoded = await admin.auth().verifyIdToken(idToken);
    const roomCode = String(req.body?.roomCode || "").trim();

    if (!/^[A-Za-z0-9_-]{3,64}$/.test(roomCode)) {
      return fail(res, 400, "Invalid classroom room code");
    }

    const snapshot = await admin.database()
      .ref("sessions/" + roomCode)
      .get();

    if (!snapshot.exists()) return fail(res, 404, "Classroom session not found");

    const session = snapshot.val() || {};
    if (session.status !== "active") {
      return fail(res, 409, "Classroom session has ended");
    }

    const isTeacher = session.teacherId === decoded.uid;
    const isParticipant = Boolean(session.participants?.[decoded.uid]);
    if (!isTeacher && !isParticipant) {
      return fail(res, 403, "User is not enrolled in this classroom");
    }

    const expiresAt = Math.floor(Date.now() / 1000) + 3600;
    const token = RtcTokenBuilder.buildTokenWithUid(
      process.env.AGORA_APP_ID,
      process.env.AGORA_APP_CERTIFICATE,
      roomCode,
      0,
      RtcRole.PUBLISHER,
      expiresAt
    );

    return res.json({ token, channelName: roomCode, expiresAt });
  } catch (error) {
    console.error("Agora token request failed:", error.message);
    return fail(res, 401, "Authentication or token service failed");
  }
});

const port = Number(process.env.PORT || 3000);
app.listen(port, "0.0.0.0", () => {
  console.log("Agora token server listening on 127.0.0.1:" + port);
});