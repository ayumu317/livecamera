package com.example.livecamera;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 120Hz tactile micro-interactions: spring button press, subtle haptics,
 * smooth crossfade transitions, staggered reveals, error feedback, and anime stamp pop celebrations.
 */
public final class UiMotionHelper {

    private static final int AMBER_STROKE_COLOR = Color.parseColor("#F59E0B");
    private static final long AMBER_FLASH_DURATION_MS = 650L;
    private static final long STAGGER_ITEM_DURATION_MS = 240L;
    private static final long SPRING_POP_DURATION_MS = 300L;
    private static final long POPOVER_SHOW_DURATION_MS = 260L;
    private static final long ERROR_SHAKE_DURATION_MS = 340L;

    private static final WeakHashMap<View, WeakReference<ObjectAnimator>> ACTIVE_SHAKES =
            new WeakHashMap<>();
    private static final WeakHashMap<MaterialCardView, AmberFlashState> ACTIVE_AMBER_FLASHES =
            new WeakHashMap<>();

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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
        }
    }

    public static void rejectHaptic(@Nullable View view) {
        if (view != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view.performHapticFeedback(HapticFeedbackConstants.REJECT);
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }
        }
    }

    public static void heavyImpact(@Nullable View view) {
        if (view != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
        }
    }

    @SuppressWarnings("deprecation")
    public static void applyForwardTransition(@Nullable Activity activity) {
        if (activity == null || !areAnimatorsEnabled()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                    Activity.OVERRIDE_TRANSITION_OPEN,
                    R.anim.slide_in_right_soft,
                    R.anim.slide_out_left_soft
            );
        } else {
            activity.overridePendingTransition(
                    R.anim.slide_in_right_soft,
                    R.anim.slide_out_left_soft
            );
        }
    }

    @SuppressWarnings("deprecation")
    public static void applyBackTransition(@Nullable Activity activity) {
        if (activity == null || !areAnimatorsEnabled()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                    Activity.OVERRIDE_TRANSITION_CLOSE,
                    R.anim.slide_in_left_soft,
                    R.anim.slide_out_right_soft
            );
        } else {
            activity.overridePendingTransition(
                    R.anim.slide_in_left_soft,
                    R.anim.slide_out_right_soft
            );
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
                .setStartDelay(0L)
                .setDuration(220L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    public static void staggerFadeSlideIn(long stepDelayMs, @Nullable View... views) {
        if (views == null || views.length == 0) {
            return;
        }
        long safeStepDelay = Math.max(0L, stepDelayMs);
        boolean animatorsEnabled = areAnimatorsEnabled();
        int visibleIndex = 0;
        for (int i = 0; i < views.length; i++) {
            View view = views[i];
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }
            view.animate().cancel();
            if (!animatorsEnabled) {
                view.setAlpha(1f);
                view.setTranslationY(0f);
            } else {
                float offsetPx = dp(view, 14f);
                view.setAlpha(0f);
                view.setTranslationY(offsetPx);
                view.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(visibleIndex * safeStepDelay)
                        .setDuration(STAGGER_ITEM_DURATION_MS)
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(() -> view.animate().setStartDelay(0L))
                        .start();
            }
            visibleIndex++;
        }
    }

    /**
     * Brisk spring pop-in for newly inserted cards, bubbles, and floating UI chips.
     * Animates compositor-only properties (alpha, translationY, scaleX, scaleY) with a light overshoot.
     */
    public static void springPopIn(@Nullable View view, long delayMs) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (!areAnimatorsEnabled()) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        float offsetPx = dp(view, 18f);
        view.setAlpha(0f);
        view.setTranslationY(offsetPx);
        view.setScaleX(0.92f);
        view.setScaleY(0.92f);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(Math.max(0L, delayMs))
                .setDuration(SPRING_POP_DURATION_MS)
                .setInterpolator(new OvershootInterpolator(1.35f))
                .withEndAction(() -> view.animate().setStartDelay(0L))
                .start();
    }

    public static void staggerSpringPopIn(long stepDelayMs, @Nullable View... views) {
        if (views == null || views.length == 0) {
            return;
        }
        long safeStep = Math.max(0L, stepDelayMs);
        int visibleIndex = 0;
        for (View view : views) {
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }
            springPopIn(view, visibleIndex * safeStep);
            visibleIndex++;
        }
    }

    public static void staggerSpringPopInList(long stepDelayMs, @Nullable List<? extends View> views) {
        if (views == null || views.isEmpty()) {
            return;
        }
        long safeStep = Math.max(0L, stepDelayMs);
        int visibleIndex = 0;
        for (View view : views) {
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }
            springPopIn(view, visibleIndex * safeStep);
            visibleIndex++;
        }
    }

    /**
     * Brisk bottom-anchored spring reveal for floating popovers (reasoning slider, context ring popover).
     * Sets visibility to VISIBLE synchronously so callers and UI tests immediately observe open state.
     */
    public static void animatePopoverShow(@Nullable View popover) {
        if (popover == null) {
            return;
        }
        popover.animate().cancel();
        popover.setVisibility(View.VISIBLE);
        if (!areAnimatorsEnabled()) {
            popover.setAlpha(1f);
            popover.setTranslationY(0f);
            popover.setScaleX(1f);
            popover.setScaleY(1f);
            return;
        }
        popover.setAlpha(0f);
        popover.setTranslationY(dp(popover, 12f));
        popover.setScaleX(0.91f);
        popover.setScaleY(0.91f);
        if (popover.getHeight() > 0) {
            popover.setPivotX(popover.getWidth() * 0.5f);
            popover.setPivotY(popover.getHeight());
        }
        popover.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(0L)
                .setDuration(POPOVER_SHOW_DURATION_MS)
                .setInterpolator(new OvershootInterpolator(1.45f))
                .start();
    }

    /**
     * Quick spring micro-pulse when a button morphs state (e.g., Send arrow <-> Stop square).
     */
    public static void pulseMorph(@Nullable View view) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (!areAnimatorsEnabled()) {
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setScaleX(0.86f);
        view.setScaleY(0.86f);
        view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(0L)
                .setDuration(220L)
                .setInterpolator(new OvershootInterpolator(1.75f))
                .start();
    }

    /**
     * Persistent pilgrimage stamp pop-in (remains visible on confirmed travel-plan proposal tickets).
     */
    public static void playPersistentStamp(@Nullable View stampView) {
        if (stampView == null) {
            return;
        }
        stampView.animate().cancel();
        stampView.setVisibility(View.VISIBLE);
        confirm(stampView);
        if (!areAnimatorsEnabled()) {
            stampView.setAlpha(1f);
            stampView.setScaleX(1f);
            stampView.setScaleY(1f);
            stampView.setRotation(-7f);
            return;
        }
        stampView.setAlpha(0f);
        stampView.setScaleX(1.72f);
        stampView.setScaleY(1.72f);
        stampView.setRotation(-16f);
        stampView.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .rotation(-7f)
                .setStartDelay(0L)
                .setDuration(320L)
                .setInterpolator(new OvershootInterpolator(2.0f))
                .start();
    }

    public static void shakeError(@Nullable View view) {
        if (view == null) {
            return;
        }
        rejectHaptic(view);

        WeakReference<ObjectAnimator> previousRef = ACTIVE_SHAKES.remove(view);
        if (previousRef != null) {
            ObjectAnimator previous = previousRef.get();
            if (previous != null) {
                previous.cancel();
            }
        }
        view.setTranslationX(0f);

        if (!areAnimatorsEnabled()) {
            return;
        }

        float d8 = dp(view, 8f);
        float d5 = dp(view, 5f);
        float d2 = dp(view, 2f);

        ObjectAnimator animator = ObjectAnimator.ofFloat(
                view,
                View.TRANSLATION_X,
                0f, -d8, d8, -d5, d5, -d2, 0f
        );
        animator.setDuration(ERROR_SHAKE_DURATION_MS);
        animator.setInterpolator(new DecelerateInterpolator());

        WeakReference<View> viewRef = new WeakReference<>(view);
        WeakReference<ObjectAnimator> animRef = new WeakReference<>(animator);

        View.OnAttachStateChangeListener detachListener = new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                ObjectAnimator runningAnim = animRef.get();
                if (runningAnim != null) {
                    runningAnim.cancel();
                }
            }
        };
        view.addOnAttachStateChangeListener(detachListener);

        animator.addListener(new AnimatorListenerAdapter() {
            private void cleanup() {
                View target = viewRef.get();
                if (target != null) {
                    target.removeOnAttachStateChangeListener(detachListener);
                    WeakReference<ObjectAnimator> activeRef = ACTIVE_SHAKES.get(target);
                    if (activeRef != null && activeRef.get() == animator) {
                        ACTIVE_SHAKES.remove(target);
                    }
                    target.setTranslationX(0f);
                }
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                cleanup();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                cleanup();
            }
        });

        ACTIVE_SHAKES.put(view, animRef);
        animator.start();
    }

    public static void flashAmberBorder(@Nullable View view) {
        if (!(view instanceof MaterialCardView)) {
            return;
        }
        MaterialCardView card = (MaterialCardView) view;
        AmberFlashState state = ACTIVE_AMBER_FLASHES.get(card);
        if (state == null) {
            state = new AmberFlashState(card.getStrokeColorStateList(), card.getStrokeWidth());
            ACTIVE_AMBER_FLASHES.put(card, state);

            WeakReference<MaterialCardView> cardRef = new WeakReference<>(card);
            final AmberFlashState trackedState = state;
            state.detachListener = new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View v) {
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View v) {
                    MaterialCardView target = cardRef.get();
                    if (target != null) {
                        restoreAmberFlash(target, trackedState);
                    }
                }
            };
            card.addOnAttachStateChangeListener(state.detachListener);
        } else if (state.restoreRunnable != null) {
            card.removeCallbacks(state.restoreRunnable);
        }

        int minStrokeWidthPx = Math.max(1, Math.round(dp(card, 2f)));
        card.setStrokeColor(ColorStateList.valueOf(AMBER_STROKE_COLOR));
        card.setStrokeWidth(Math.max(state.originalStrokeWidth, minStrokeWidthPx));

        WeakReference<MaterialCardView> cardRef = new WeakReference<>(card);
        final AmberFlashState trackedState = state;
        Runnable restoreRunnable = () -> {
            MaterialCardView target = cardRef.get();
            if (target != null) {
                restoreAmberFlash(target, trackedState);
            }
        };
        state.restoreRunnable = restoreRunnable;
        card.postDelayed(restoreRunnable, AMBER_FLASH_DURATION_MS);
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
                .setStartDelay(0L)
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

    private static void restoreAmberFlash(
            @NonNull MaterialCardView card,
            @NonNull AmberFlashState state
    ) {
        if (ACTIVE_AMBER_FLASHES.get(card) != state) {
            return;
        }
        ACTIVE_AMBER_FLASHES.remove(card);
        if (state.restoreRunnable != null) {
            card.removeCallbacks(state.restoreRunnable);
            state.restoreRunnable = null;
        }
        if (state.detachListener != null) {
            card.removeOnAttachStateChangeListener(state.detachListener);
            state.detachListener = null;
        }
        if (state.originalStrokeColor != null) {
            card.setStrokeColor(state.originalStrokeColor);
        } else {
            card.setStrokeColor(Color.TRANSPARENT);
        }
        card.setStrokeWidth(state.originalStrokeWidth);
    }

    private static boolean areAnimatorsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private static float dp(@NonNull View view, float value) {
        return value * view.getResources().getDisplayMetrics().density;
    }

    private static final class AmberFlashState {
        @Nullable
        final ColorStateList originalStrokeColor;
        final int originalStrokeWidth;
        @Nullable
        Runnable restoreRunnable;
        @Nullable
        View.OnAttachStateChangeListener detachListener;

        AmberFlashState(@Nullable ColorStateList originalStrokeColor, int originalStrokeWidth) {
            this.originalStrokeColor = originalStrokeColor;
            this.originalStrokeWidth = originalStrokeWidth;
        }
    }
}
