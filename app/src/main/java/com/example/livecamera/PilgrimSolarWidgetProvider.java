package com.example.livecamera;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Stage 6B 4x2 Home Screen Golden-Hour & Next-Stop Solar App Widget.
 * Strictly RemoteViews-safe, powered by offline NOAA ephemeris ({@link PilgrimSolarHelper}),
 * piggybacking on {@link PilgrimAppWidgetProvider#requestRefresh(Context)} plus tap-to-refresh.
 */
public class PilgrimSolarWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "PilgrimSolarWidget";

    public static final String ACTION_REFRESH_SOLAR =
            "com.example.livecamera.action.REFRESH_SOLAR_WIDGET";

    private static final int REQUEST_CODE_HEADER = 4401;
    private static final int REQUEST_CODE_CAMERA = 4402;
    private static final int REQUEST_CODE_PLAN = 4403;
    private static final int REQUEST_CODE_REFRESH = 4404;

    @Override
    public void onReceive(@NonNull Context context, @NonNull Intent intent) {
        if (intent != null && ACTION_REFRESH_SOLAR.equals(intent.getAction())) {
            try {
                requestRefresh(context);
            } catch (Exception e) {
                Log.w(TAG, "Unable to refresh solar widget on tap", e);
            }
        }
        super.onReceive(context, intent);
    }

    @Override
    public void onUpdate(
            @NonNull Context context,
            @NonNull AppWidgetManager appWidgetManager,
            @NonNull int[] appWidgetIds
    ) {
        if (appWidgetIds.length == 0) {
            return;
        }
        try {
            PilgrimSolarWidgetHelper.SolarWidgetState state =
                    PilgrimSolarWidgetHelper.resolveCurrentState(context, System.currentTimeMillis());
            RemoteViews remoteViews = buildRemoteViews(context, state);
            for (int widgetId : appWidgetIds) {
                appWidgetManager.updateAppWidget(widgetId, remoteViews);
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to update solar home widget", e);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(
            @NonNull Context context,
            @NonNull AppWidgetManager appWidgetManager,
            int appWidgetId,
            @NonNull Bundle newOptions
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        try {
            PilgrimSolarWidgetHelper.SolarWidgetState state =
                    PilgrimSolarWidgetHelper.resolveCurrentState(context, System.currentTimeMillis());
            RemoteViews remoteViews = buildRemoteViews(context, state);
            appWidgetManager.updateAppWidget(appWidgetId, remoteViews);
        } catch (Exception e) {
            Log.w(TAG, "Unable to refresh resized solar widget", e);
        }
    }

    public static void requestRefresh(@Nullable Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        Context safeContext = appContext != null ? appContext : context;
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(safeContext);
            if (manager == null) {
                return;
            }
            ComponentName component = new ComponentName(safeContext, PilgrimSolarWidgetProvider.class);
            int[] widgetIds = manager.getAppWidgetIds(component);
            if (widgetIds == null || widgetIds.length == 0) {
                return;
            }
            PilgrimSolarWidgetHelper.SolarWidgetState state =
                    PilgrimSolarWidgetHelper.resolveCurrentState(safeContext, System.currentTimeMillis());
            RemoteViews remoteViews = buildRemoteViews(safeContext, state);
            manager.updateAppWidget(widgetIds, remoteViews);
        } catch (Exception e) {
            Log.w(TAG, "Unable to request solar widget refresh", e);
        }
    }

    public static boolean isPinWidgetSupported(@Nullable Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return false;
        }
        Context appContext = context.getApplicationContext();
        Context safeContext = appContext != null ? appContext : context;
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(safeContext);
            return manager != null && manager.isRequestPinAppWidgetSupported();
        } catch (Exception e) {
            Log.w(TAG, "Unable to query pin solar widget support", e);
            return false;
        }
    }

    public static boolean requestPinWidget(@Nullable Context context) {
        if (!isPinWidgetSupported(context) || context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return false;
        }
        Context appContext = context.getApplicationContext();
        Context safeContext = appContext != null ? appContext : context;
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(safeContext);
            if (manager == null) {
                return false;
            }
            ComponentName provider = new ComponentName(safeContext, PilgrimSolarWidgetProvider.class);
            return manager.requestPinAppWidget(provider, null, null);
        } catch (Exception e) {
            Log.w(TAG, "Unable to request pinning solar widget", e);
            return false;
        }
    }

    @NonNull
    static RemoteViews buildRemoteViews(
            @NonNull Context context,
            @NonNull PilgrimSolarWidgetHelper.SolarWidgetState state
    ) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_pilgrim_solar);

        boolean dark = state.isDarkTheme;
        int accentColor = resolveAccentColor(dark, state.themeKey);
        int warmGoldColor = dark ? Color.parseColor("#FBBF24") : Color.parseColor("#B45309");
        int titleColor = dark ? Color.parseColor("#F2F5FF") : Color.parseColor("#181D31");
        int subtitleColor = dark ? Color.parseColor("#B6C2E2") : Color.parseColor("#4B5773");
        int pillTextColor = dark ? Color.parseColor("#E8EEFF") : Color.parseColor("#232B45");

        int rootBgRes = dark ? R.drawable.bg_widget_solar_dark : R.drawable.bg_widget_solar_light;
        int pillBgRes = dark ? R.drawable.bg_widget_pill_dark : R.drawable.bg_widget_pill_light;
        int phaseBgRes = state.isGoldenOrBlue
                ? R.drawable.bg_widget_solar_golden
                : pillBgRes;
        int phaseTextColor = state.isGoldenOrBlue
                ? Color.parseColor("#7C2D12")
                : accentColor;

        views.setInt(R.id.layoutSolarWidgetRoot, "setBackgroundResource", rootBgRes);
        views.setInt(R.id.tvSolarWidgetPhase, "setBackgroundResource", phaseBgRes);
        views.setInt(R.id.btnSolarWidgetCamera, "setBackgroundResource", pillBgRes);
        views.setInt(R.id.btnSolarWidgetPlan, "setBackgroundResource", pillBgRes);
        views.setInt(R.id.btnSolarWidgetRefresh, "setBackgroundResource", pillBgRes);

        views.setTextViewText(R.id.tvSolarWidgetEyebrow, "☀ " + state.eyebrow);
        views.setTextViewText(R.id.tvSolarWidgetSpot, state.spotName);
        views.setTextViewText(R.id.tvSolarWidgetPhase, state.phaseLabel);
        views.setTextViewText(R.id.tvSolarWidgetGolden, state.goldenWindowLine);
        views.setTextViewText(R.id.tvSolarWidgetSunTimes, state.sunTimesLine);
        views.setProgressBar(R.id.pbSolarWidgetArc, 100, state.daylightProgressPercent, false);

        views.setTextColor(R.id.tvSolarWidgetEyebrow, warmGoldColor);
        views.setTextColor(R.id.tvSolarWidgetSpot, titleColor);
        views.setTextColor(R.id.tvSolarWidgetPhase, phaseTextColor);
        views.setTextColor(R.id.tvSolarWidgetGolden, titleColor);
        views.setTextColor(R.id.tvSolarWidgetSunTimes, subtitleColor);

        views.setTextColor(R.id.tvSolarWidgetCameraLabel, pillTextColor);
        views.setTextColor(R.id.tvSolarWidgetPlanLabel, pillTextColor);
        views.setTextColor(R.id.tvSolarWidgetRefreshLabel, pillTextColor);
        views.setInt(R.id.ivSolarWidgetCameraIcon, "setColorFilter", accentColor);
        views.setInt(R.id.ivSolarWidgetPlanIcon, "setColorFilter", warmGoldColor);

        // Header tap -> Travel Plan if active plan exists, else Diary / Camera
        String headerTarget = state.planId > 0
                ? ShareIntentHelper.TARGET_TRAVEL_PLAN
                : (state.hasRealTarget ? ShareIntentHelper.TARGET_DIARY : ShareIntentHelper.TARGET_TRAVEL_PLAN);
        Intent headerIntent = ShareIntentHelper.buildQuickLaunchIntent(context, headerTarget, state.planId);
        PendingIntent headerPending = PendingIntent.getActivity(
                context,
                REQUEST_CODE_HEADER,
                headerIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.layoutSolarWidgetHeader, headerPending);
        views.setOnClickPendingIntent(R.id.layoutSolarWidgetTimeline, headerPending);

        // Quick Pill 1: Solar Ghost Camera aimed at target coordinates
        Intent cameraIntent = ShareIntentHelper.buildSolarCameraLaunchIntent(
                context,
                state.spotName,
                state.latitude,
                state.longitude
        );
        PendingIntent cameraPending = PendingIntent.getActivity(
                context,
                REQUEST_CODE_CAMERA,
                cameraIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.btnSolarWidgetCamera, cameraPending);

        // Quick Pill 2: Travel Plan Solar Schedule
        Intent planIntent = ShareIntentHelper.buildQuickLaunchIntent(
                context,
                ShareIntentHelper.TARGET_TRAVEL_PLAN,
                state.planId
        );
        PendingIntent planPending = PendingIntent.getActivity(
                context,
                REQUEST_CODE_PLAN,
                planIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.btnSolarWidgetPlan, planPending);

        // Quick Pill 3: Instant offline ephemeris refresh
        Intent refreshIntent = new Intent(context, PilgrimSolarWidgetProvider.class);
        refreshIntent.setAction(ACTION_REFRESH_SOLAR);
        PendingIntent refreshPending = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_REFRESH,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.btnSolarWidgetRefresh, refreshPending);

        return views;
    }

    private static int resolveAccentColor(boolean isDarkTheme, @NonNull String themeKey) {
        if (isDarkTheme) {
            return Color.parseColor("#9DA9FF");
        }
        if (AppThemeStyler.THEME_MINT.equals(themeKey)) {
            return Color.parseColor("#0B7A74");
        }
        if (AppThemeStyler.THEME_WARM.equals(themeKey)) {
            return Color.parseColor("#BA4A1B");
        }
        return Color.parseColor("#4758EB");
    }
}
