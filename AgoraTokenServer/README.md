VR Classroom Agora Token Server

This server must run behind HTTPS. It keeps the Agora certificate and Firebase service-account credentials off both APKs.

Required environment variables:
AGORA_APP_ID=4c1115e9ae774391b2b8f2472e10446c
AGORA_APP_CERTIFICATE=your_private_agora_primary_certificate
FIREBASE_DATABASE_URL=https://immersivevrclassroom-default-rtdb.firebaseio.com/
FIREBASE_SERVICE_ACCOUNT_JSON={paste the Firebase service-account JSON as a protected secret}
PORT=3000

Download the Firebase service-account JSON from Firebase Console > Project settings > Service accounts. Never commit it.

Run locally:
npm install
npm start

Production requires HTTPS through a reverse proxy such as Caddy or Nginx. Store environment variables in the hosting provider secret settings.