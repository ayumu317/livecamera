package com.example.livecamera;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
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
import java.util.WeakHashMap;

/**
 * 120Hz tactile micro-interactions: spring button press, subtle haptics,
 * smooth crossfade transitions, staggered reveals, error feedback, and anime stamp pop celebrations.
 */
public final class UiMotionHelper {

    private static final int AMBER_STROKE_COLOR = Color.parseColor("#F59E0B");
    private static final long AMBER_FLASH_DURATION_MS = 650L;
    private static final long STAGGER_ITEM_DURATION_MS = 240L;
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

    public static void shakeError(@Nullable View view) {
        if (view == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT);
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }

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
