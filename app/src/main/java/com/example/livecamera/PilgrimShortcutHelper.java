package com.example.livecamera;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import java.util.Collections;
import java.util.Locale;

/**
 * Manages Android dynamic App Shortcuts and home-screen pinned shortcuts for active
 * travel plans, and persists the active travel plan snapshot for reuse across mobile
 * integration surfaces (shortcuts in S1, widget in S2, notifications in S3).
 */
public final class PilgrimShortcutHelper {

    private static final String TAG = "PilgrimShortcutHelper";
    public static final String PREFS_NAME = "livecamera_mobile_integration";
    private static final String KEY_ACTIVE_PLAN_ID = "active_travel_plan_id";
    private static final String KEY_ACTIVE_PLAN_NAME = "active_travel_plan_name";
    private static final String KEY_ACTIVE_PLAN_NEXT_STOP = "active_travel_plan_next_stop";
    private static final String KEY_ACTIVE_PLAN_CHECKED = "active_travel_plan_checked";
    private static final String KEY_ACTIVE_PLAN_TOTAL = "active_travel_plan_total";
    private static final String KEY_ACTIVE_PLAN_UPDATED_MS = "active_travel_plan_updated_ms";

    public static final String DYNAMIC_SHORTCUT_ACTIVE_PLAN = "dynamic_active_travel_plan";
    private static final String PINNED_SHORTCUT_PREFIX = "pinned_travel_plan_";

    public static final class ActivePlanSnapshot {
        public final int planId;
        @NonNull
        public final String planName;
        @NonNull
        public final String nextStopName;
        public final int checkedCount;
        public final int totalCount;
        public final long updatedMs;

        public ActivePlanSnapshot(
                int planId,
                @Nullable String planName,
                @Nullable String nextStopName,
                int checkedCount,
                int totalCount,
                long updatedMs
        ) {
            this.planId = Math.max(0, planId);
            this.planName = clean(planName);
            this.nextStopName = clean(nextStopName);
            this.totalCount = Math.max(0, totalCount);
            this.checkedCount = Math.max(0, Math.min(checkedCount, this.totalCount));
            this.updatedMs = Math.max(0L, updatedMs);
        }

        public boolean isValid() {
            return planId > 0 && !planName.isEmpty();
        }
    }

    private PilgrimShortcutHelper() {
    }

    @NonNull
    public static String formatShortPlanLabel(@Nullable String planName) {
        String cleanName = clean(planName);
        if (cleanName.isEmpty()) {
            return "继续行程";
        }
        if (cleanName.length() > 8) {
            return cleanName.substring(0, 8) + "…";
        }
        return cleanName;
    }

    @NonNull
    public static String formatLongPlanLabel(@Nullable String planName, int checkedCount, int totalCount) {
        String cleanName = clean(planName);
        if (cleanName.isEmpty()) {
            return "继续当前巡礼行程";
        }
        if (totalCount > 0) {
            int safeChecked = Math.max(0, Math.min(checkedCount, totalCount));
            return String.format(Locale.CHINA, "继续行程 · %s (%d/%d)", cleanName, safeChecked, totalCount);
        }
        return "继续行程 · " + cleanName;
    }

    @NonNull
    public static String buildPinnedShortcutId(int planId) {
        return PINNED_SHORTCUT_PREFIX + Math.max(0, planId);
    }

    public static void saveActivePlanSnapshot(
            @Nullable SharedPreferences prefs,
            @Nullable ActivePlanSnapshot snapshot
    ) {
        if (prefs == null || snapshot == null || !snapshot.isValid()) {
            return;
        }
        prefs.edit()
                .putInt(KEY_ACTIVE_PLAN_ID, snapshot.planId)
                .putString(KEY_ACTIVE_PLAN_NAME, snapshot.planName)
                .putString(KEY_ACTIVE_PLAN_NEXT_STOP, snapshot.nextStopName)
                .putInt(KEY_ACTIVE_PLAN_CHECKED, snapshot.checkedCount)
                .putInt(KEY_ACTIVE_PLAN_TOTAL, snapshot.totalCount)
                .putLong(KEY_ACTIVE_PLAN_UPDATED_MS, snapshot.updatedMs)
                .apply();
    }

    @Nullable
    public static ActivePlanSnapshot loadActivePlanSnapshot(@Nullable Context context) {
        if (context == null) {
            return null;
        }
        return loadActivePlanSnapshot(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
    }

    @Nullable
    public static ActivePlanSnapshot loadActivePlanSnapshot(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return null;
        }
        int planId = prefs.getInt(KEY_ACTIVE_PLAN_ID, 0);
        String planName = prefs.getString(KEY_ACTIVE_PLAN_NAME, "");
        if (planId <= 0 || clean(planName).isEmpty()) {
            return null;
        }
        return new ActivePlanSnapshot(
                planId,
                planName,
                prefs.getString(KEY_ACTIVE_PLAN_NEXT_STOP, ""),
                prefs.getInt(KEY_ACTIVE_PLAN_CHECKED, 0),
                prefs.getInt(KEY_ACTIVE_PLAN_TOTAL, 0),
                prefs.getLong(KEY_ACTIVE_PLAN_UPDATED_MS, 0L)
        );
    }

    public static void syncActiveTravelPlanShortcut(
            @Nullable Context context,
            int planId,
            @Nullable String planName,
            @Nullable String nextStopName,
            int checkedCount,
            int totalCount
    ) {
        if (context == null || planId <= 0 || clean(planName).isEmpty()) {
            return;
        }
        ActivePlanSnapshot snapshot = new ActivePlanSnapshot(
                planId,
                planName,
                nextStopName,
                checkedCount,
                totalCount,
                System.currentTimeMillis()
        );
        saveActivePlanSnapshot(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), snapshot);

        try {
            Intent launchIntent = ShareIntentHelper.buildQuickLaunchIntent(
                    context,
                    ShareIntentHelper.TARGET_TRAVEL_PLAN,
                    planId
            );
            ShortcutInfoCompat shortcut = new ShortcutInfoCompat.Builder(context, DYNAMIC_SHORTCUT_ACTIVE_PLAN)
                    .setShortLabel(formatShortPlanLabel(snapshot.planName))
                    .setLongLabel(formatLongPlanLabel(snapshot.planName, snapshot.checkedCount, snapshot.totalCount))
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_route_plan))
                    .setIntent(launchIntent)
                    .build();
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut);
        } catch (Exception e) {
            Log.w(TAG, "Unable to push dynamic travel plan shortcut", e);
        }
    }

    public static void clearActiveTravelPlanShortcut(@Nullable Context context) {
        if (context == null) {
            return;
        }
        try {
            ShortcutManagerCompat.removeDynamicShortcuts(
                    context,
                    Collections.singletonList(DYNAMIC_SHORTCUT_ACTIVE_PLAN)
            );
        } catch (Exception e) {
            Log.w(TAG, "Unable to remove dynamic travel plan shortcut", e);
        }
    }

    public static boolean isPinShortcutSupported(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        try {
            return ShortcutManagerCompat.isRequestPinShortcutSupported(context);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean requestPinTravelPlanShortcut(
            @Nullable Context context,
            int planId,
            @Nullable String planName
    ) {
        if (context == null || planId <= 0 || clean(planName).isEmpty()) {
            return false;
        }
        if (!isPinShortcutSupported(context)) {
            return false;
        }
        try {
            Intent launchIntent = ShareIntentHelper.buildQuickLaunchIntent(
                    context,
                    ShareIntentHelper.TARGET_TRAVEL_PLAN,
                    planId
            );
            ShortcutInfoCompat shortcut = new ShortcutInfoCompat.Builder(context, buildPinnedShortcutId(planId))
                    .setShortLabel(formatShortPlanLabel(planName))
                    .setLongLabel("巡礼行程 · " + clean(planName))
                    .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                    .setIntent(launchIntent)
                    .build();
            return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null);
        } catch (Exception e) {
            Log.w(TAG, "Unable to pin travel plan shortcut", e);
            return false;
        }
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
