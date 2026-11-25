package com.example.livecamera;

import android.annotation.SuppressLint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.Nullable;

/**
 * 120Hz tactile micro-interactions: spring button press, subtle haptics,
 * smooth crossfade transitions, and anime stamp pop celebrations.
 */
public final class UiMotionHelper {

    private UiMotionHelper() {
    }

    @SuppressLint("ClickableViewAccessibility")
    public static void attachSpringPress(@Nullable View view) {
        if (view == null) {
            return;
        }
        view.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().cancel();
                v.animate()
                        .scaleX(0.965f)
                        .scaleY(0.965f)
                        .setDuration(90L)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().cancel();
                v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(170L)
                        .setInterpolator(new OvershootInterpolator(1.6f))
                        .start();
            }
            return false;
        });
    }

    public static void tick(@Nullable View view) {
        if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
    }

    public static void confirm(@Nullable View view) {
        if (view != null) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
        }
    }

    public static void softFadeSlideIn(@Nullable View view, float offsetPx) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        view.setAlpha(0.55f);
        view.setTranslationY(offsetPx);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    public static void playStampCelebration(@Nullable View stampView) {
        if (stampView == null) {
            return;
        }
        stampView.animate().cancel();
        stampView.setVisibility(View.VISIBLE);
        stampView.setAlpha(0f);
        stampView.setScaleX(1.65f);
        stampView.setScaleY(1.65f);
        stampView.setRotation(-12f);
        confirm(stampView);
        stampView.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .rotation(-4f)
                .setDuration(300L)
                .setInterpolator(new OvershootInterpolator(2.1f))
                .withEndAction(() -> stampView.postDelayed(() -> {
                    if (stampView.isAttachedToWindow()) {
                        stampView.animate()
                                .alpha(0f)
                                .scaleX(0.92f)
                                .scaleY(0.92f)
                                .setDuration(260L)
                                .withEndAction(() -> stampView.setVisibility(View.GONE))
                                .start();
                    }
                }, 1350L))
                .start();
    }
}
