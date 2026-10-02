import re
import glob

files = glob.glob('app/src/main/java/com/vrclassroom/app/*.java')
for fpath in files:
    with open(fpath, 'r', encoding='utf-8') as f:
        content = f.read()
    
    # Strip stale Unity/Agora imports
    content = re.sub(r'import com\.vrclassroom\.app\.(UnityBridge|UnityTokenProvider|AgoraTokenProvider|ScreenShareService);\n', '', content)
    
    # Do specific fixes
    if 'JoinSessionActivity' in fpath:
        content = re.sub(r'UnityTokenProvider\.requestToken.*?\}\);', r'''Intent launchIntent = new Intent(JoinSessionActivity.this, StudentSessionActivity.class);
                                        launchIntent.putExtra("roomCode", code);
                                        launchIntent.putExtra("teacherName", "");
                                        startActivity(launchIntent);
                                        finish();''', content, flags=re.DOTALL)
    if 'StudentHomeActivity' in fpath:
        content = re.sub(r'btnEnterVrClassroom\.setEnabled\(false\);\s*btnEnterVrClassroom\.setText\(R\.string\.preparing_vr_classroom\);\s*UnityTokenProvider\.requestToken.*?\}\);', r'''btnEnterVrClassroom.setEnabled(true);
        btnEnterVrClassroom.setText(R.string.btn_enter_vr_classroom);
        Intent launchIntent = new Intent(StudentHomeActivity.this, StudentSessionActivity.class);
        launchIntent.putExtra("roomCode", currentRoomCode);
        launchIntent.putExtra("teacherName", currentTeacherName);
        startActivity(launchIntent);''', content, flags=re.DOTALL)

    with open(fpath, 'w', encoding='utf-8') as f:
        f.write(content)
