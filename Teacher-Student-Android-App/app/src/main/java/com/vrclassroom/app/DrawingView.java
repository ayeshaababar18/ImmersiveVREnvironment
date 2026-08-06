package com.vrclassroom.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class DrawingView extends View {

    private Paint mPaint;
    private Path mPath;
    private int mCurrentColor = Color.BLACK;
    private float mCurrentBrushSize = 10f;
    
    private final List<Stroke> mStrokes = new ArrayList<>();
    
    private Stroke mCurrentStroke;
    
    // Listener to report finished strokes
    public interface OnStrokeCompletedListener {
        void onStrokeCompleted(Stroke stroke);
    }
    private OnStrokeCompletedListener mListener;

    public DrawingView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setupDrawing();
    }

    private void setupDrawing() {
        mPaint = new Paint();
        mPaint.setAntiAlias(true);
        mPaint.setDither(true);
        mPaint.setColor(mCurrentColor);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeJoin(Paint.Join.ROUND);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setStrokeWidth(mCurrentBrushSize);
        mPath = new Path();
    }

    public void setOnStrokeCompletedListener(OnStrokeCompletedListener listener) {
        mListener = listener;
    }

    public void setColor(String hexColor) {
        mCurrentColor = Color.parseColor(hexColor);
        mPaint.setColor(mCurrentColor);
    }

    public void setEraser(boolean isEraser) {
        if (isEraser) {
            // Treat eraser as white color for simplicity (assuming white board)
            mCurrentColor = Color.WHITE;
            mPaint.setColor(mCurrentColor);
            mCurrentBrushSize = 40f;
            mPaint.setStrokeWidth(mCurrentBrushSize);
        } else {
            mCurrentBrushSize = 10f;
            mPaint.setStrokeWidth(mCurrentBrushSize);
        }
    }

    public void clearBoard() {
        mStrokes.clear();
        mPath.reset();
        invalidate();
    }
    
    // Set board state from remote
    public void setStrokes(List<Stroke> strokes) {
        mStrokes.clear();
        mStrokes.addAll(strokes);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        
        // Background
        canvas.drawColor(Color.WHITE);

        // Draw past strokes
        for (Stroke stroke : mStrokes) {
            Paint paint = new Paint();
            paint.setAntiAlias(true);
            paint.setDither(true);
            paint.setColor(Color.parseColor(stroke.color));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(stroke.size);

            Path path = new Path();
            if (stroke.points != null && !stroke.points.isEmpty()) {
                path.moveTo(stroke.points.get(0).x * getWidth(), stroke.points.get(0).y * getHeight());
                for (int i = 1; i < stroke.points.size(); i++) {
                    path.lineTo(stroke.points.get(i).x * getWidth(), stroke.points.get(i).y * getHeight());
                }
                canvas.drawPath(path, paint);
            }
        }

        // Draw current path
        if (!mPath.isEmpty()) {
            mPaint.setColor(mCurrentColor);
            mPaint.setStrokeWidth(mCurrentBrushSize);
            canvas.drawPath(mPath, mPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float touchX = event.getX();
        float touchY = event.getY();

        // Normalize coordinates for cross-platform sync
        float normX = touchX / getWidth();
        float normY = touchY / getHeight();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                mPath.moveTo(touchX, touchY);
                mCurrentStroke = new Stroke(String.format("#%06X", (0xFFFFFF & mCurrentColor)), mCurrentBrushSize);
                mCurrentStroke.points.add(new PointF(normX, normY));
                break;
            case MotionEvent.ACTION_MOVE:
                mPath.lineTo(touchX, touchY);
                if (mCurrentStroke != null) {
                    mCurrentStroke.points.add(new PointF(normX, normY));
                }
                break;
            case MotionEvent.ACTION_UP:
                mPath.lineTo(touchX, touchY);
                if (mCurrentStroke != null) {
                    mCurrentStroke.points.add(new PointF(normX, normY));
                    mStrokes.add(mCurrentStroke);
                    if (mListener != null) {
                        mListener.onStrokeCompleted(mCurrentStroke);
                    }
                }
                mPath.reset();
                break;
            default:
                return false;
        }

        invalidate();
        return true;
    }

    public static class Stroke {
        public String color;
        public float size;
        public List<PointF> points = new ArrayList<>();

        public Stroke() {}

        public Stroke(String color, float size) {
            this.color = color;
            this.size = size;
        }
    }

    public static class PointF {
        public float x;
        public float y;

        public PointF() {}

        public PointF(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }
}
