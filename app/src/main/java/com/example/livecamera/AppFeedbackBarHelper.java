package com.example.livecamera;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Floating frosted-glass feedback & undo bar anchored above system gesture/IME insets.
 * Supports all 5 app themes, graded haptics, instant fallback when animators are disabled,
 * and guaranteed commit-or-undo semantics when replaced or timed out.
 */
public final class AppFeedbackBarHelper {

    public enum Tone {
        NEUTRAL,
        SUCCESS,
        WARNING,
        ERROR
    }

    public static final long DEFAULT_DURATION_MS = 3000L;
    public static final long DEFAULT_UNDO_DURATION_MS = 4500L;

    public interface Handle {
        boolean isShowing();

        void dismiss(boolean commitPendingIfAny);
    }

    /**
     * Pure JVM-testable state machine guaranteeing single execution of either undo or commit.
     */
    static final class UndoSessionState {
        private boolean committed;
        private boolean undone;
        private boolean dismissed;

        synchronized boolean triggerUndo() {
            if (committed || undone || dismissed) {
                return false;
            }
            undone = true;
            dismissed = true;
            return true;
        }

        synchronized boolean triggerCommit() {
            if (committed || undone || dismissed) {
                return false;
            }
            committed = true;
            dismissed = true;
            return true;
        }

        synchronized void markDismissed() {
            dismissed = true;
        }

        synchronized boolean isActive() {
            return !committed && !undone && !dismissed;
        }

        synchronized boolean isCommitted() {
            return committed;
        }

        synchronized boolean isUndone() {
            return undone;
        }

        synchronized boolean isDismissed() {
            return dismissed;
        }
    }

    private static final long SHOW_ANIM_DURATION_MS = 260L;
    private static final long DISMISS_ANIM_DURATION_MS = 190L;
    private static final int MAX_WIDTH_DP = 520;
    private static final int HORIZONTAL_MARGIN_DP = 16;
    private static final int BOTTOM_MARGIN_DP = 16;

    private static final int EMERALD_LIGHT = Color.parseColor("#059669");
    private static final int EMERALD_DARK = Color.parseColor("#34D399");
    private static final int AMBER_LIGHT = Color.parseColor("#D97706");
    private static final int AMBER_DARK = Color.parseColor("#FBBF24");
    private static final int ROSE_LIGHT = Color.parseColor("#E11D48");
    private static final int ROSE_DARK = Color.parseColor("#FB7185");

    private static final WeakHashMap<Activity, ActiveBar> ACTIVE_BARS = new WeakHashMap<>();
    @Nullable
    private static Handler mainHandler;

    @NonNull
    private static synchronized Handler getMainHandler() {
        if (mainHandler == null) {
            mainHandler = new Handler(Looper.getMainLooper());
        }
        return mainHandler;
    }

    private static final Handle NO_OP_HANDLE = new Handle() {
        @Override
        public boolean isShowing() {
            return false;
        }

        @Override
        public void dismiss(boolean commitPendingIfAny) {
        }
    };

    private AppFeedbackBarHelper() {
    }

    @NonNull
    public static Handle show(
            @Nullable Activity activity,
            @NonNull String message,
            @NonNull Tone tone
    ) {
        return show(activity, message, tone, DEFAULT_DURATION_MS);
    }

    @NonNull
    public static Handle show(
            @Nullable Activity activity,
            @NonNull String message,
            @NonNull Tone tone,
            long durationMs
    ) {
        long resolvedDuration = durationMs > 0L ? durationMs : DEFAULT_DURATION_MS;
        return showInternal(activity, message, tone, null, resolvedDuration, null, null);
    }

    @NonNull
    public static Handle showUndo(
            @Nullable Activity activity,
            @NonNull String message,
            @NonNull String actionLabel,
            long durationMs,
            @NonNull Runnable onAction,
            @Nullable Runnable onDismissedWithoutAction
    ) {
        long resolvedDuration = durationMs > 0L ? durationMs : DEFAULT_UNDO_DURATION_MS;
        return showInternal(
                activity,
                message,
                Tone.NEUTRAL,
                actionLabel,
                resolvedDuration,
                onAction,
                onDismissedWithoutAction
        );
    }

    public static void dismissActive(@Nullable Activity activity, boolean commitPendingIfAny) {
        if (activity == null) {
            return;
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            WeakReference<Activity> activityRef = new WeakReference<>(activity);
            getMainHandler().post(() -> {
                Activity target = activityRef.get();
                if (target != null) {
                    dismissActiveOnMain(target, commitPendingIfAny);
                }
            });
            return;
        }
        dismissActiveOnMain(activity, commitPendingIfAny);
    }

    private static void dismissActiveOnMain(@NonNull Activity activity, boolean commitPendingIfAny) {
        ActiveBar active = ACTIVE_BARS.remove(activity);
        if (active != null) {
            active.dismissInternal(commitPendingIfAny, true);
        }
    }

    @NonNull
    private static Handle showInternal(
            @Nullable Activity activity,
            @NonNull String message,
            @NonNull Tone tone,
            @Nullable String actionLabel,
            long durationMs,
            @Nullable Runnable onAction,
            @Nullable Runnable onDismissedWithoutAction
    ) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return NO_OP_HANDLE;
        }
        String trimmedMessage = message.trim();
        if (trimmedMessage.isEmpty()) {
            return NO_OP_HANDLE;
        }

        if (Looper.myLooper() != Looper.getMainLooper()) {
            DeferredHandle deferred = new DeferredHandle();
            WeakReference<Activity> activityRef = new WeakReference<>(activity);
            getMainHandler().post(() -> {
                Activity target = activityRef.get();
                if (target == null || target.isFinishing() || target.isDestroyed()) {
                    return;
                }
                Handle realHandle = showOnMain(
                        target,
                        trimmedMessage,
                        tone,
                        actionLabel,
                        durationMs,
                        onAction,
                        onDismissedWithoutAction
                );
                deferred.bind(realHandle);
            });
            return deferred;
        }

        return showOnMain(
                activity,
                trimmedMessage,
                tone,
                actionLabel,
                durationMs,
                onAction,
                onDismissedWithoutAction
        );
    }

    @NonNull
    private static Handle showOnMain(
            @NonNull Activity activity,
            @NonNull String message,
            @NonNull Tone tone,
            @Nullable String actionLabel,
            long durationMs,
            @Nullable Runnable onAction,
            @Nullable Runnable onDismissedWithoutAction
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return NO_OP_HANDLE;
        }
        View contentView = activity.findViewById(android.R.id.content);
        if (!(contentView instanceof ViewGroup)) {
            return NO_OP_HANDLE;
        }
        ViewGroup contentRoot = (ViewGroup) contentView;

        // Flush any active previous bar WITH commitPendingIfAny = true so pending commits are never lost.
        ActiveBar previous = ACTIVE_BARS.remove(activity);
        if (previous != null) {
            previous.dismissInternal(true, true);
        }

        View inflated = LayoutInflater.from(activity)
                .inflate(R.layout.view_app_feedback_bar, contentRoot, false);
        if (!(inflated instanceof MaterialCardView)) {
            return NO_OP_HANDLE;
        }
        MaterialCardView cardView = (MaterialCardView) inflated;

        TextView tvDot = cardView.findViewById(R.id.tvFeedbackDot);
        TextView tvMessage = cardView.findViewById(R.id.tvFeedbackMessage);
        MaterialButton btnAction = cardView.findViewById(R.id.btnFeedbackAction);

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        applyGlassTheme(activity, cardView, tvDot, tvMessage, btnAction, palette, tone);

        tvMessage.setText(message);

        boolean hasAction = actionLabel != null && !actionLabel.trim().isEmpty() && onAction != null;
        UndoSessionState undoState = hasAction ? new UndoSessionState() : null;

        ActiveBar activeBar = new ActiveBar(
                activity,
                cardView,
                undoState,
                onAction,
                onDismissedWithoutAction
        );

        if (hasAction && btnAction != null) {
            btnAction.setText(actionLabel.trim());
            btnAction.setVisibility(View.VISIBLE);
            UiMotionHelper.attachSpringPress(btnAction);
            btnAction.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                activeBar.handleActionClick();
            });
        } else if (btnAction != null) {
            btnAction.setVisibility(View.GONE);
        }

        int horizontalMarginPx = dp(activity, HORIZONTAL_MARGIN_DP);
        int baseBottomMarginPx = dp(activity, BOTTOM_MARGIN_DP);
        int bottomInsetPx = resolveBottomInsetPx(contentRoot);
        int maxWidthPx = dp(activity, MAX_WIDTH_DP);
        int availableWidthPx = activity.getResources().getDisplayMetrics().widthPixels
                - (horizontalMarginPx * 2);
        int targetWidth = availableWidthPx > maxWidthPx
                ? maxWidthPx
                : ViewGroup.LayoutParams.MATCH_PARENT;

        ViewGroup.MarginLayoutParams lp;
        if (contentRoot instanceof FrameLayout) {
            FrameLayout.LayoutParams frameLp = new FrameLayout.LayoutParams(
                    targetWidth,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
            );
            lp = frameLp;
        } else {
            lp = new ViewGroup.MarginLayoutParams(
                    targetWidth,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
        lp.leftMargin = horizontalMarginPx;
        lp.rightMargin = horizontalMarginPx;
        lp.bottomMargin = bottomInsetPx + baseBottomMarginPx;

        cardView.setElevation(dp(activity, 12));
        cardView.setTranslationZ(dp(activity, 4));

        ViewCompat.setOnApplyWindowInsetsListener(cardView, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int updatedBottom = Math.max(sysBars.bottom, ime.bottom) + baseBottomMarginPx;
            ViewGroup.LayoutParams currentLp = v.getLayoutParams();
            if (currentLp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams marginLp = (ViewGroup.MarginLayoutParams) currentLp;
                if (marginLp.bottomMargin != updatedBottom) {
                    marginLp.bottomMargin = updatedBottom;
                    v.setLayoutParams(marginLp);
                }
            }
            return insets;
        });

        ACTIVE_BARS.put(activity, activeBar);
        contentRoot.addView(cardView, lp);
        activeBar.attachAndShow(durationMs, tone);
        return activeBar;
    }

    private static void applyGlassTheme(
            @NonNull Activity activity,
            @NonNull MaterialCardView cardView,
            @Nullable TextView tvDot,
            @Nullable TextView tvMessage,
            @Nullable MaterialButton btnAction,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Tone tone
    ) {
        int baseFill = palette.isDark ? palette.surfaceElevated : palette.surface;
        int fillAlpha = palette.isDark ? 236 : 242;
        cardView.setCardBackgroundColor(withAlpha(baseFill, fillAlpha));
        cardView.setRadius(dp(activity, 20));
        cardView.setStrokeWidth(Math.max(1, dp(activity, 1)));

        int accentColor = resolveToneAccentColor(palette, tone);
        int strokeColor = tone == Tone.NEUTRAL
                ? withAlpha(palette.stroke, palette.isDark ? 225 : 230)
                : withAlpha(accentColor, palette.isDark ? 155 : 125);
        cardView.setStrokeColor(strokeColor);

        if (tvDot != null) {
            GradientDrawable dotDrawable = new GradientDrawable();
            dotDrawable.setShape(GradientDrawable.OVAL);
            dotDrawable.setColor(accentColor);
            tvDot.setBackground(dotDrawable);
        }

        if (tvMessage != null) {
            tvMessage.setTextColor(palette.textPrimary);
        }

        if (btnAction != null) {
            btnAction.setBackgroundTintList(ColorStateList.valueOf(palette.primaryButtonBg));
            btnAction.setTextColor(palette.primaryButtonFg);
            btnAction.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primaryButtonFg, 48)));
        }
    }

    private static int resolveToneAccentColor(
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Tone tone
    ) {
        switch (tone) {
            case SUCCESS:
                return palette.isDark ? EMERALD_DARK : EMERALD_LIGHT;
            case WARNING:
                return palette.isDark ? AMBER_DARK : AMBER_LIGHT;
            case ERROR:
                return palette.isDark ? ROSE_DARK : ROSE_LIGHT;
            case NEUTRAL:
            default:
                return palette.primary;
        }
    }

    private static int resolveBottomInsetPx(@NonNull View view) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(view);
        if (insets == null) {
            return 0;
        }
        Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
        Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
        return Math.max(sysBars.bottom, ime.bottom);
    }

    private static void performGradedHaptic(@NonNull View view, @NonNull Tone tone) {
        switch (tone) {
            case SUCCESS:
                UiMotionHelper.confirm(view);
                break;
            case ERROR:
                UiMotionHelper.rejectHaptic(view);
                break;
            case WARNING:
            case NEUTRAL:
            default:
                UiMotionHelper.tick(view);
                break;
        }
    }

    private static boolean areAnimatorsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int dp(@NonNull Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static void safeRemoveFromParent(@Nullable View view) {
        if (view == null) {
            return;
        }
        ViewParent parent = view.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(view);
        }
    }

    private static final class DeferredHandle implements Handle {
        private final AtomicReference<Handle> delegateRef = new AtomicReference<>();
        private volatile boolean pendingDismiss;
        private volatile boolean pendingCommit;

        void bind(@NonNull Handle handle) {
            delegateRef.set(handle);
            if (pendingDismiss) {
                handle.dismiss(pendingCommit);
            }
        }

        @Override
        public boolean isShowing() {
            Handle delegate = delegateRef.get();
            return delegate != null && delegate.isShowing();
        }

        @Override
        public void dismiss(boolean commitPendingIfAny) {
            pendingDismiss = true;
            pendingCommit = commitPendingIfAny;
            Handle delegate = delegateRef.get();
            if (delegate != null) {
                delegate.dismiss(commitPendingIfAny);
            }
        }
    }

    private static final class ActiveBar implements Handle {
        private final WeakReference<Activity> activityRef;
        @Nullable
        private MaterialCardView barView;
        @Nullable
        private final UndoSessionState undoState;
        @Nullable
        private final Runnable onAction;
        @Nullable
        private final Runnable onDismissedWithoutAction;
        private final Runnable autoDismissRunnable;
        private final View.OnAttachStateChangeListener attachListener;

        private boolean showing = true;

        ActiveBar(
                @NonNull Activity activity,
                @NonNull MaterialCardView barView,
                @Nullable UndoSessionState undoState,
                @Nullable Runnable onAction,
                @Nullable Runnable onDismissedWithoutAction
        ) {
            this.activityRef = new WeakReference<>(activity);
            this.barView = barView;
            this.undoState = undoState;
            this.onAction = onAction;
            this.onDismissedWithoutAction = onDismissedWithoutAction;
            this.autoDismissRunnable = () -> dismissInternal(true, false);
            this.attachListener = new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View v) {
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View v) {
                    handleDetached(v);
                }
            };
        }

        void attachAndShow(long durationMs, @NonNull Tone tone) {
            MaterialCardView view = this.barView;
            if (view == null) {
                showing = false;
                return;
            }
            view.addOnAttachStateChangeListener(attachListener);
            performGradedHaptic(view, tone);

            view.animate().cancel();
            if (!areAnimatorsEnabled()) {
                view.setAlpha(1f);
                view.setTranslationY(0f);
                view.setScaleX(1f);
                view.setScaleY(1f);
            } else {
                Activity activity = activityRef.get();
                float startOffset = activity != null
                        ? dp(activity, 28)
                        : 28f * view.getResources().getDisplayMetrics().density;
                view.setAlpha(0f);
                view.setTranslationY(startOffset);
                view.setScaleX(0.96f);
                view.setScaleY(0.96f);
                view.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(0L)
                        .setDuration(SHOW_ANIM_DURATION_MS)
                        .setInterpolator(new OvershootInterpolator(1.25f))
                        .start();
            }

            view.postDelayed(autoDismissRunnable, durationMs);
        }

        void handleActionClick() {
            if (undoState == null) {
                dismissInternal(false, false);
                return;
            }
            if (!undoState.triggerUndo()) {
                return;
            }
            dismissViewInternal(false);
            if (onAction != null) {
                onAction.run();
            }
        }

        @Override
        public boolean isShowing() {
            return showing;
        }

        @Override
        public void dismiss(boolean commitPendingIfAny) {
            if (Looper.myLooper() != Looper.getMainLooper()) {
                getMainHandler().post(() -> dismissInternal(commitPendingIfAny, false));
                return;
            }
            dismissInternal(commitPendingIfAny, false);
        }

        void dismissInternal(boolean commitPendingIfAny, boolean immediate) {
            boolean shouldCommit = false;
            if (undoState != null) {
                if (commitPendingIfAny) {
                    shouldCommit = undoState.triggerCommit();
                } else {
                    undoState.markDismissed();
                }
            }

            dismissViewInternal(immediate);

            if (shouldCommit && onDismissedWithoutAction != null) {
                onDismissedWithoutAction.run();
            }
        }

        private void dismissViewInternal(boolean immediate) {
            showing = false;
            Activity activity = activityRef.get();
            if (activity != null && ACTIVE_BARS.get(activity) == this) {
                ACTIVE_BARS.remove(activity);
            }

            MaterialCardView view = this.barView;
            this.barView = null;
            if (view == null) {
                return;
            }
            view.removeCallbacks(autoDismissRunnable);
            view.removeOnAttachStateChangeListener(attachListener);
            ViewCompat.setOnApplyWindowInsetsListener(view, null);
            view.animate().cancel();

            boolean activityGone = activity == null || activity.isFinishing() || activity.isDestroyed();
            if (immediate || activityGone || !areAnimatorsEnabled() || !view.isAttachedToWindow()) {
                safeRemoveFromParent(view);
                return;
            }

            float endOffset = dp(activity, 22);
            view.animate()
                    .alpha(0f)
                    .translationY(endOffset)
                    .scaleX(0.97f)
                    .scaleY(0.97f)
                    .setStartDelay(0L)
                    .setDuration(DISMISS_ANIM_DURATION_MS)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> safeRemoveFromParent(view))
                    .start();
        }

        private void handleDetached(@NonNull View detachedView) {
            showing = false;
            detachedView.removeCallbacks(autoDismissRunnable);
            detachedView.removeOnAttachStateChangeListener(attachListener);
            ViewCompat.setOnApplyWindowInsetsListener(detachedView, null);
            detachedView.animate().cancel();
            Activity activity = activityRef.get();
            if (activity != null && ACTIVE_BARS.get(activity) == this) {
                ACTIVE_BARS.remove(activity);
            }
            if (this.barView == detachedView) {
                this.barView = null;
            }
        }
    }
}
