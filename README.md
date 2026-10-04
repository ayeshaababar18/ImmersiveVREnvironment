# Immersive VR Classroom

Final-year project combining a native Android learning-management and teacher
console app with a WebVR classroom powered by A-Frame and Jitsi Meet.

## Product scope

The teacher teaches entirely from the Android 2D console. Students use the
Android app for enrollment, class information, and session entry, then attend
the live lesson inside an immersive WebVR classroom.

### Teacher experience

- Create separate persistent classes with subject/section.
- Enroll students by registered email, review the roster, and remove students.
- Post class announcements and maintain announcement history.
- Publish the next-class schedule to every enrolled student's dashboard.
- Start a class-specific session or a one-off quick session.
- Teach using live microphone audio, stable Android screen sharing, and a
  synchronized whiteboard without entering VR.
- View live VR attendance, hand raises, microphone state, mute one/all students,
  remove a participant, share the session code, and end the lesson.
- Review attendance and previous-session history.

### Student experience

- Receive teacher-managed enrollment using the registered student email.
- See only enrolled classes, teacher, classmates, schedule, announcement, and
  live/idle status.
- Join live class sessions directly from the class card.
- Class sessions enforce enrollment; a leaked meeting code does not bypass the
  class roster.
- Enter the immersive WebVR classroom, hear the teacher, view the shared screen
  and whiteboard, see classmates, and raise a hand.
- Receive teacher mute/removal/end-session state and return safely to Android.

## Main architecture

- `Teacher-Student-Android-App`: Firebase Authentication, Realtime Database,
  persistent classes, enrollment, and teacher console.
- **WebVR Integration**: A-Frame based 3D classroom and Jitsi Meet WebRTC for
  live audio/video streaming, embedded seamlessly within Android WebViews 
  (`vr_classroom.html` and `teacher_dashboard.html`).
- Firebase Realtime Database: `users`, `classes`, `enrollments`,
  and `sessions` nodes.

## Firebase rules

Rules are in `Teacher-Student-Android-App/database.rules.json`. The class and
enrollment implementation uses the existing deployed schema: teachers own and
manage class records, while authenticated students read the classes assigned to
them. No extra database node or rules migration is required.
