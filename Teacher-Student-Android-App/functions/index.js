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
