const {onCall, HttpsError} = require("firebase-functions/v2/https");
const {initializeApp} = require("firebase-admin/app");
const {getAuth} = require("firebase-admin/auth");

initializeApp();

exports.createUnityToken = onCall({region: "asia-south1"}, async (request) => {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Sign in before opening the VR classroom.");
  }

  const uid = request.auth.uid;
  const user = await getAuth().getUser(uid);
  if (user.disabled) {
    throw new HttpsError("permission-denied", "This account is disabled.");
  }

  const customToken = await getAuth().createCustomToken(uid, {
    unityClient: true,
  });
  return {customToken, uid};
});

const {getDatabase} = require("firebase-admin/database");
const {defineSecret} = require("firebase-functions/params");
const {RtcTokenBuilder, RtcRole} = require("agora-token");

const AGORA_APP_ID = defineSecret("AGORA_APP_ID");
const AGORA_APP_CERTIFICATE = defineSecret("AGORA_APP_CERTIFICATE");

// Issues a short-lived token only after Firebase verifies classroom access.
exports.issueAgoraToken = onCall({
  region: "asia-south1",
  secrets: [AGORA_APP_ID, AGORA_APP_CERTIFICATE],
}, async (request) => {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Sign in before joining a classroom.");
  }
  const roomCode = String(request.data?.roomCode || "").trim();
  if (!/^[A-Za-z0-9_-]{3,64}$/.test(roomCode)) {
    throw new HttpsError("invalid-argument", "A valid classroom room code is required.");
  }

  const uid = request.auth.uid;
  const snapshot = await getDatabase().ref(`sessions/${roomCode}`).get();
  if (!snapshot.exists()) throw new HttpsError("not-found", "Classroom session was not found.");
  const session = snapshot.val() || {};
  if (session.status !== "active") throw new HttpsError("failed-precondition", "This classroom session has ended.");

  const isTeacher = session.teacherId === uid;
  const isParticipant = Boolean(session.participants && session.participants[uid]);
  if (!isTeacher && !isParticipant) {
    throw new HttpsError("permission-denied", "You are not enrolled in this classroom.");
  }

  const role = RtcRole.PUBLISHER;
  const expiresAt = Math.floor(Date.now() / 1000) + 3600;
  const token = RtcTokenBuilder.buildTokenWithUid(
    AGORA_APP_ID.value(), AGORA_APP_CERTIFICATE.value(), roomCode, 0, role, expiresAt);
  return {token, appId: AGORA_APP_ID.value(), channelName: roomCode, expiresAt};
});