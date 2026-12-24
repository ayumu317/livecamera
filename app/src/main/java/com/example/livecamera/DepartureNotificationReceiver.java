package com.example.livecamera;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Set;

/**
 * Handles notification action button taps from the ongoing Departure Mode companion card:
 * quick-check-in next stop, open external map navigation via geo: URI, and stop companion mode.
 */
public class DepartureNotificationReceiver extends BroadcastReceiver {

    private static final String TAG = "DepartureNotifyReceiver";

    public static final String ACTION_CHECKIN_NEXT =
            "com.example.livecamera.action.DEPARTURE_CHECKIN_NEXT";
    public static final String ACTION_NAVIGATE_NEXT =
            "com.example.livecamera.action.DEPARTURE_NAVIGATE_NEXT";
    public static final String ACTION_STOP_COMPANION =
            "com.example.livecamera.action.DEPARTURE_STOP_COMPANION";

    public static final String EXTRA_PLAN_ID = "extra_departure_plan_id";
    public static final String EXTRA_STOP_KEY = "extra_departure_stop_key";
    public static final String EXTRA_GEO_URI = "extra_departure_geo_uri";

    @Override
    public void onReceive(@NonNull Context context, @Nullable Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (ACTION_STOP_COMPANION.equals(action)) {
            DepartureNotificationHelper.stopCompanion(context);
            return;
        }

        int planId = resolvePlanId(context, intent);
        if (ACTION_CHECKIN_NEXT.equals(action)) {
            handleCheckInNext(context, planId, intent.getStringExtra(EXTRA_STOP_KEY));
            return;
        }

        if (ACTION_NAVIGATE_NEXT.equals(action)) {
            handleNavigateNext(context, planId, intent.getStringExtra(EXTRA_GEO_URI));
        }
    }

    private void handleCheckInNext(
            @NonNull Context context,
            int planId,
            @Nullable String explicitStopKey
    ) {
        if (planId <= 0) {
            return;
        }
        String targetStopKey = explicitStopKey == null ? "" : explicitStopKey.trim();
        if (targetStopKey.isEmpty()) {
            List<DepartureNotificationHelper.StopEntry> stops =
                    DepartureNotificationHelper.loadStopsForPlan(context, planId);
            TravelDepartureHelper departureHelper = new TravelDepartureHelper(context);
            Set<String> checkedKeys = departureHelper.getCheckedStopKeys(planId);
            DepartureNotificationHelper.StopEntry nextStop =
                    DepartureNotificationHelper.findNextUncheckedStop(stops, checkedKeys);
            if (nextStop == null || nextStop.stopKey.isEmpty()) {
                return;
            }
            targetStopKey = nextStop.stopKey;
        }
        DepartureNotificationHelper.markStopCheckedAndSync(context, planId, targetStopKey);
    }

    private void handleNavigateNext(
            @NonNull Context context,
            int planId,
            @Nullable String explicitGeoUri
    ) {
        String geoUri = explicitGeoUri == null ? "" : explicitGeoUri.trim();
        if (geoUri.isEmpty() && planId > 0) {
            List<DepartureNotificationHelper.StopEntry> stops =
                    DepartureNotificationHelper.loadStopsForPlan(context, planId);
            TravelDepartureHelper departureHelper = new TravelDepartureHelper(context);
            Set<String> checkedKeys = departureHelper.getCheckedStopKeys(planId);
            DepartureNotificationHelper.StopEntry nextStop =
                    DepartureNotificationHelper.findNextUncheckedStop(stops, checkedKeys);
            geoUri = DepartureNotificationHelper.buildGeoNavigationUri(nextStop);
        }
        if (geoUri.isEmpty()) {
            return;
        }
        try {
            Intent navIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(geoUri));
            navIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(navIntent);
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "No navigation app available for geo URI", e);
            Toast.makeText(context, "未找到可用的地图导航应用", Toast.LENGTH_SHORT).show();
        } catch (SecurityException e) {
            Log.w(TAG, "Blocked launching navigation activity from broadcast receiver", e);
        }
    }

    private int resolvePlanId(@NonNull Context context, @NonNull Intent intent) {
        int planId = intent.getIntExtra(EXTRA_PLAN_ID, 0);
        if (planId > 0) {
            return planId;
        }
        planId = DepartureNotificationHelper.getActiveCompanionPlanId(context);
        if (planId > 0) {
            return planId;
        }
        return DepartureNotificationHelper.getSavedCompanionPlanId(context);
    }
}
