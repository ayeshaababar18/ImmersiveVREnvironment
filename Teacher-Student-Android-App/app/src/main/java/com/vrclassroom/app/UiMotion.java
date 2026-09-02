package com.vrclassroom.app;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/** Shared, restrained motion used by both teacher and student experiences. */
public final class UiMotion {
    private UiMotion() {}

    public static void animateEntrance(View view, long delayMs) {
        if (view == null) return;
        view.setAlpha(0f);
        view.setTranslationY(18f);
        view.animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(260L).start();
    }

    public static void addPressFeedback(View root) {
        if (root == null) return;
        if (root.isClickable()) {
            root.setOnTouchListener((view, event) -> {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.98f).scaleY(0.98f).setDuration(70L).start();
                } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(110L).start();
                }
                return false;
            });
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) addPressFeedback(group.getChildAt(i));
        }
    }
}
