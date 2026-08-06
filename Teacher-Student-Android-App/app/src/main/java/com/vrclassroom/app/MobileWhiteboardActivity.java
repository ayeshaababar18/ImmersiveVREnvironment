package com.vrclassroom.app;

import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.Toast;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;

public class MobileWhiteboardActivity extends AppCompatActivity {

    private DrawingView drawingView;
    private String roomCode;
    private DatabaseReference whiteboardRef;
    
    private ImageButton btnColorBlack, btnColorRed, btnColorBlue, btnColorGreen;
    private MaterialButton btnEraser;
    private boolean isEraserMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mobile_whiteboard);

        roomCode = getIntent().getStringExtra("roomCode");
        if (roomCode == null || roomCode.isEmpty()) {
            Toast.makeText(this, "Room Code not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        whiteboardRef = FirebaseDatabase.getInstance().getReference()
                .child("sessions").child(roomCode).child("whiteboard");

        drawingView = findViewById(R.id.drawingView);
        btnColorBlack = findViewById(R.id.btnColorBlack);
        btnColorRed = findViewById(R.id.btnColorRed);
        btnColorBlue = findViewById(R.id.btnColorBlue);
        btnColorGreen = findViewById(R.id.btnColorGreen);
        btnEraser = findViewById(R.id.btnEraser);
        
        MaterialButton btnClearBoard = findViewById(R.id.btnClearBoard);
        ImageButton btnBack = findViewById(R.id.btnBack);

        btnBack.setOnClickListener(v -> finish());
        btnClearBoard.setOnClickListener(v -> {
            drawingView.clearBoard();
            whiteboardRef.child("strokes").removeValue();
        });

        btnColorBlack.setOnClickListener(v -> setColor("#000000"));
        btnColorRed.setOnClickListener(v -> setColor("#F44336"));
        btnColorBlue.setOnClickListener(v -> setColor("#2196F3"));
        btnColorGreen.setOnClickListener(v -> setColor("#4CAF50"));
        
        btnEraser.setOnClickListener(v -> {
            isEraserMode = true;
            drawingView.setEraser(true);
            updateToolSelection(btnEraser);
        });

        // Initialize tool selection
        setColor("#000000");

        // Listen for stroke completions to push to Firebase
        drawingView.setOnStrokeCompletedListener(stroke -> {
            String strokeId = whiteboardRef.child("strokes").push().getKey();
            if (strokeId != null) {
                whiteboardRef.child("strokes").child(strokeId).setValue(stroke);
            }
        });

        // Listen for incoming strokes (in case another device draws or on first load)
        whiteboardRef.child("strokes").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    drawingView.clearBoard();
                    return;
                }
                
                List<DrawingView.Stroke> remoteStrokes = new ArrayList<>();
                for (DataSnapshot strokeSnap : snapshot.getChildren()) {
                    DrawingView.Stroke s = strokeSnap.getValue(DrawingView.Stroke.class);
                    if (s != null) {
                        remoteStrokes.add(s);
                    }
                }
                drawingView.setStrokes(remoteStrokes);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private void setColor(String hexCode) {
        isEraserMode = false;
        drawingView.setEraser(false);
        drawingView.setColor(hexCode);

        switch (hexCode) {
            case "#000000": updateToolSelection(btnColorBlack); break;
            case "#F44336": updateToolSelection(btnColorRed); break;
            case "#2196F3": updateToolSelection(btnColorBlue); break;
            case "#4CAF50": updateToolSelection(btnColorGreen); break;
        }
    }

    private void updateToolSelection(View selectedBtn) {
        btnColorBlack.setAlpha(0.5f);
        btnColorRed.setAlpha(0.5f);
        btnColorBlue.setAlpha(0.5f);
        btnColorGreen.setAlpha(0.5f);
        btnEraser.setAlpha(0.5f);

        selectedBtn.setAlpha(1.0f);
    }
}