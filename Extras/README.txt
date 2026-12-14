Spark-compatible update

Teacher-Student-Classroom-Spark.apk is rebuilt after removing the Cloud Functions
dependency from the native Android app. Enter VR now passes the signed-in
Firebase ID token directly to Unity; no Blaze plan and no second Unity login are
required.

SHA-256: 86199BD76A4E040DE2E823693277ED4BEA6FF1F8F4F67205DABFAC226C728ABA

The Unity source is updated in VR-Classroom-Unity-App/Assets/Scripts. Build the
Unity APK from the already-open Unity project after it finishes importing the
new FirebaseRestDatabase.cs script. The existing Unity APK in Builds predates
this Spark handoff and should not be distributed as the final matching pair.
