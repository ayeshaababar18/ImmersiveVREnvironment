package com.vrclassroom.app;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * AttendanceReportActivity
 *
 * Shows a full attendance report for a completed or ongoing session.
 * Data is read from:  attendance/<roomCode>/<userId>
 *   - displayName : string
 *   - joinedAt    : long (epoch ms)
 *   - leftAt      : long (epoch ms, optional if still in session)
 *   - isTeacher   : boolean
 *
 * Launched from TeacherSessionActivity with extras:
 *   - "roomCode"   : String
 *   - "sessionDate": String  (e.g. "2026-07-22")
 */
public class AttendanceReportActivity extends AppCompatActivity {

    private static final SimpleDateFormat TIME_FORMAT =
            new SimpleDateFormat("hh:mm a", Locale.getDefault());

    private String roomCode;

    private TextView tvAttendanceTitle;
    private TextView tvAttendanceSummary;
    private LinearLayout llAttendanceList;
    private MaterialButton btnExportAttendance;

    private DatabaseReference attendanceRef;
    private ValueEventListener attendanceListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_attendance_report);

        roomCode = getIntent().getStringExtra("roomCode");
        String sessionDate = getIntent().getStringExtra("sessionDate");

        if (roomCode == null) {
            Toast.makeText(this, "Room code missing", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Bind views
        tvAttendanceTitle   = findViewById(R.id.tvAttendanceTitle);
        tvAttendanceSummary = findViewById(R.id.tvAttendanceSummary);
        llAttendanceList    = findViewById(R.id.llAttendanceList);
        btnExportAttendance = findViewById(R.id.btnExportAttendance);

        View btnBack = findViewById(R.id.btnBackAttendance);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        tvAttendanceTitle.setText("Attendance — Room " + roomCode);
        if (sessionDate != null && !sessionDate.isEmpty()) {
            tvAttendanceSummary.setText("Date: " + sessionDate);
        }

        btnExportAttendance.setOnClickListener(v -> exportAttendanceAsText());

        loadAttendance();
    }

    private void loadAttendance() {
        attendanceRef = FirebaseDatabase.getInstance()
                .getReference("attendance")
                .child(roomCode);

        attendanceListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                llAttendanceList.removeAllViews();

                if (!snapshot.hasChildren()) {
                    TextView empty = new TextView(AttendanceReportActivity.this);
                    empty.setText("No attendance data recorded yet.");
                    empty.setTextColor(getResources().getColor(R.color.text_hint));
                    empty.setTextSize(15f);
                    empty.setPadding(0, 12, 0, 12);
                    llAttendanceList.addView(empty);
                    tvAttendanceSummary.setText("0 students attended");
                    return;
                }

                int studentCount = 0;
                List<String> exportLines = new ArrayList<>();
                exportLines.add("Attendance Report — Room: " + roomCode);
                exportLines.add("─────────────────────────");

                for (DataSnapshot child : snapshot.getChildren()) {
                    String name     = child.child("displayName").getValue(String.class);
                    Long joinedAt   = child.child("joinedAt").getValue(Long.class);
                    Long leftAt     = child.child("leftAt").getValue(Long.class);
                    Boolean teacher = child.child("isTeacher").getValue(Boolean.class);

                    if (Boolean.TRUE.equals(teacher)) continue; // Skip teacher row
                    studentCount++;

                    // Build readable duration
                    String joinStr   = joinedAt != null ? TIME_FORMAT.format(new Date(joinedAt)) : "—";
                    String leftStr   = leftAt   != null ? TIME_FORMAT.format(new Date(leftAt))   : "Still in session";
                    String duration  = (joinedAt != null && leftAt != null)
                            ? formatDuration(leftAt - joinedAt)
                            : "—";

                    String displayName = (name != null && !name.isEmpty()) ? name : "Unknown Student";

                    // Inflate row
                    View row = getLayoutInflater().inflate(R.layout.item_attendance_row, llAttendanceList, false);
                    TextView tvName     = row.findViewById(R.id.tvAttendanceName);
                    TextView tvJoined   = row.findViewById(R.id.tvAttendanceJoined);
                    TextView tvLeft     = row.findViewById(R.id.tvAttendanceLeft);
                    TextView tvDuration = row.findViewById(R.id.tvAttendanceDuration);

                    tvName.setText(displayName);
                    tvJoined.setText("Joined: " + joinStr);
                    tvLeft.setText("Left: " + leftStr);
                    tvDuration.setText("Duration: " + duration);

                    llAttendanceList.addView(row);

                    exportLines.add(studentCount + ". " + displayName + " | In: " + joinStr + " | Out: " + leftStr + " | " + duration);
                }

                tvAttendanceSummary.setText(studentCount + " student" + (studentCount == 1 ? "" : "s") + " attended");

                // Store for export
                llAttendanceList.setTag(String.join("\n", exportLines));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(AttendanceReportActivity.this, "Failed to load attendance", Toast.LENGTH_SHORT).show();
            }
        };

        attendanceRef.addValueEventListener(attendanceListener);
    }

    private void exportAttendanceAsText() {
        Object tag = llAttendanceList.getTag();
        String report = (tag instanceof String) ? (String) tag : "No data";

        android.content.Intent shareIntent = new android.content.Intent(android.content.Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(android.content.Intent.EXTRA_TEXT, report);
        shareIntent.putExtra(android.content.Intent.EXTRA_SUBJECT, "Attendance Report — Room " + roomCode);
        startActivity(android.content.Intent.createChooser(shareIntent, "Export Attendance"));
    }

    private static String formatDuration(long millis) {
        long totalSeconds = millis / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        if (minutes == 0) return seconds + "s";
        return minutes + "m " + seconds + "s";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (attendanceRef != null && attendanceListener != null) {
            attendanceRef.removeEventListener(attendanceListener);
        }
    }
}
