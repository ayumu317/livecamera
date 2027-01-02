package com.example.livecamera;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Manages the ongoing Departure Mode companion notification (channel, progress bar,
 * quick-navigation / quick-check-in / stop actions) and persists the viewed plan's
 * ordered stop snapshot for cross-feature integration (notification actions, widget,
 * and photo EXIF nearby stop check-in assist).
 */
public final class DepartureNotificationHelper {

    private static final String TAG = "DepartureNotifyHelper";

    public static final String CHANNEL_ID = "pilgrim_departure_companion";
    public static final String CHANNEL_NAME = "出发模式行中伴随";
    public static final int NOTIFICATION_ID = 4301;

    private static final int REQUEST_CODE_CONTENT = 4310;
    private static final int REQUEST_CODE_NAVIGATE = 4311;
    private static final int REQUEST_CODE_CHECKIN = 4312;
    private static final int REQUEST_CODE_STOP = 4313;

    private static final String KEY_COMPANION_ENABLED = "departure_companion_enabled";
    private static final String KEY_COMPANION_ACTIVE_PLAN_ID = "departure_companion_active_plan_id";
    private static final String KEY_COMPANION_ACTIVE_PLAN_NAME = "departure_companion_active_plan_name";
    private static final String KEY_COMPANION_ACTIVE_STOPS_JSON = "departure_companion_active_stops_json";

    private static final String KEY_SAVED_PLAN_ID = "departure_companion_saved_plan_id";
    private static final String KEY_SAVED_PLAN_NAME = "departure_companion_saved_plan_name";
    private static final String KEY_SAVED_PLAN_STOPS_JSON = "departure_companion_saved_stops_json";

    private static final Gson GSON = new Gson();

    public static final class StopEntry {
        public final String stopKey;
        public final String name;
        public final String address;
        public final double latitude;
        public final double longitude;
        public final boolean hasCoords;

        public StopEntry(
                @Nullable String stopKey,
                @Nullable String name,
                @Nullable String address,
                double latitude,
                double longitude,
                boolean hasCoords
        ) {
            this.stopKey = clean(stopKey);
            this.name = clean(name);
            this.address = clean(address);
            boolean validCoords = hasCoords
                    && TravelDepartureHelper.isValidCoordinatePair(latitude, longitude);
            this.latitude = validCoords ? latitude : 0.0;
            this.longitude = validCoords ? longitude : 0.0;
            this.hasCoords = validCoords;
        }
    }

    private DepartureNotificationHelper() {
    }

    @NonNull
    public static List<StopEntry> fromAttractions(
            @Nullable List<TourTravelAttractionResult> attractions
    ) {
        List<StopEntry> result = new ArrayList<>();
        if (attractions == null || attractions.isEmpty()) {
            return result;
        }
        for (TourTravelAttractionResult item : attractions) {
            if (item == null) {
                continue;
            }
            boolean hasCoords = TravelDepartureHelper.hasValidCoordinates(item);
            double lat = hasCoords && item.getLatitude() != null ? item.getLatitude() : 0.0;
            double lng = hasCoords && item.getLongitude() != null ? item.getLongitude() : 0.0;
            result.add(new StopEntry(
                    TravelDepartureHelper.buildStopKey(item),
                    item.getAttractionName(),
                    item.getAddress(),
                    lat,
                    lng,
                    hasCoords
            ));
        }
        return result;
    }

    public static void savePlanStopsSnapshot(
            @Nullable Context context,
            int planId,
            @Nullable String planName,
            @Nullable List<StopEntry> stops
    ) {
        if (context == null) {
            return;
        }
        savePlanStopsSnapshot(getPrefs(context), planId, planName, stops);
    }

    public static void savePlanStopsSnapshot(
            @Nullable SharedPreferences prefs,
            int planId,
            @Nullable String planName,
            @Nullable List<StopEntry> stops
    ) {
        if (prefs == null || planId <= 0) {
            return;
        }
        String serializedStops = serializeStops(stops);
        SharedPreferences.Editor editor = prefs.edit()
                .putInt(KEY_SAVED_PLAN_ID, planId)
                .putString(KEY_SAVED_PLAN_NAME, clean(planName))
                .putString(KEY_SAVED_PLAN_STOPS_JSON, serializedStops);
        if (prefs.getBoolean(KEY_COMPANION_ENABLED, false)
                && prefs.getInt(KEY_COMPANION_ACTIVE_PLAN_ID, 0) == planId) {
            editor.putString(KEY_COMPANION_ACTIVE_PLAN_NAME, clean(planName))
                    .putString(KEY_COMPANION_ACTIVE_STOPS_JSON, serializedStops);
        }
        editor.apply();
    }

    @NonNull
    public static List<StopEntry> loadSavedPlanStops(@Nullable Context context) {
        if (context == null) {
            return new ArrayList<>();
        }
        return loadSavedPlanStops(getPrefs(context));
    }

    @NonNull
    public static List<StopEntry> loadSavedPlanStops(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return new ArrayList<>();
        }
        return deserializeStops(prefs.getString(KEY_SAVED_PLAN_STOPS_JSON, ""));
    }

    public static int getSavedCompanionPlanId(@Nullable Context context) {
        if (context == null) {
            return 0;
        }
        return getSavedCompanionPlanId(getPrefs(context));
    }

    public static int getSavedCompanionPlanId(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return 0;
        }
        return Math.max(0, prefs.getInt(KEY_SAVED_PLAN_ID, 0));
    }

    @NonNull
    public static String getSavedCompanionPlanName(@Nullable Context context) {
        if (context == null) {
            return "";
        }
        return getSavedCompanionPlanName(getPrefs(context));
    }

    @NonNull
    public static String getSavedCompanionPlanName(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return "";
        }
        return clean(prefs.getString(KEY_SAVED_PLAN_NAME, ""));
    }

    public static boolean isCompanionActive(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        return isCompanionActive(getPrefs(context));
    }

    public static boolean isCompanionActive(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return false;
        }
        return prefs.getBoolean(KEY_COMPANION_ENABLED, false)
                && prefs.getInt(KEY_COMPANION_ACTIVE_PLAN_ID, 0) > 0;
    }

    public static boolean isCompanionActiveForPlan(@Nullable Context context, int planId) {
        if (context == null || planId <= 0) {
            return false;
        }
        return isCompanionActiveForPlan(getPrefs(context), planId);
    }

    public static boolean isCompanionActiveForPlan(@Nullable SharedPreferences prefs, int planId) {
        if (prefs == null || planId <= 0) {
            return false;
        }
        return prefs.getBoolean(KEY_COMPANION_ENABLED, false)
                && prefs.getInt(KEY_COMPANION_ACTIVE_PLAN_ID, 0) == planId;
    }

    public static int getActiveCompanionPlanId(@Nullable Context context) {
        if (context == null) {
            return 0;
        }
        return getActiveCompanionPlanId(getPrefs(context));
    }

    public static int getActiveCompanionPlanId(@Nullable SharedPreferences prefs) {
        if (prefs == null || !prefs.getBoolean(KEY_COMPANION_ENABLED, false)) {
            return 0;
        }
        return Math.max(0, prefs.getInt(KEY_COMPANION_ACTIVE_PLAN_ID, 0));
    }

    @NonNull
    public static List<StopEntry> loadStopsForPlan(@Nullable Context context, int planId) {
        if (context == null || planId <= 0) {
            return new ArrayList<>();
        }
        return loadStopsForPlan(getPrefs(context), planId);
    }

    @NonNull
    public static List<StopEntry> loadStopsForPlan(@Nullable SharedPreferences prefs, int planId) {
        if (prefs == null || planId <= 0) {
            return new ArrayList<>();
        }
        if (prefs.getInt(KEY_COMPANION_ACTIVE_PLAN_ID, 0) == planId) {
            List<StopEntry> activeStops = deserializeStops(
                    prefs.getString(KEY_COMPANION_ACTIVE_STOPS_JSON, "")
            );
            if (!activeStops.isEmpty()) {
                return activeStops;
            }
        }
        if (prefs.getInt(KEY_SAVED_PLAN_ID, 0) == planId) {
            return deserializeStops(prefs.getString(KEY_SAVED_PLAN_STOPS_JSON, ""));
        }
        return new ArrayList<>();
    }

    @NonNull
    public static String getPlanNameForPlan(@Nullable Context context, int planId) {
        if (context == null || planId <= 0) {
            return "";
        }
        return getPlanNameForPlan(getPrefs(context), planId);
    }

    @NonNull
    public static String getPlanNameForPlan(@Nullable SharedPreferences prefs, int planId) {
        if (prefs == null || planId <= 0) {
            return "";
        }
        if (prefs.getInt(KEY_COMPANION_ACTIVE_PLAN_ID, 0) == planId) {
            String activeName = clean(prefs.getString(KEY_COMPANION_ACTIVE_PLAN_NAME, ""));
            if (!activeName.isEmpty()) {
                return activeName;
            }
        }
        if (prefs.getInt(KEY_SAVED_PLAN_ID, 0) == planId) {
            return clean(prefs.getString(KEY_SAVED_PLAN_NAME, ""));
        }
        return "";
    }

    public static boolean hasNotificationPermission(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    @NonNull
    public static String buildNotificationTitle(@Nullable String planName, int checked, int total) {
        String cleanName = clean(planName);
        if (cleanName.isEmpty()) {
            cleanName = "巡礼行程";
        }
        int safeTotal = Math.max(0, total);
        if (safeTotal <= 0) {
            return cleanName;
        }
        int safeChecked = Math.max(0, Math.min(checked, safeTotal));
        return String.format(Locale.CHINA, "%s (%d/%d)", cleanName, safeChecked, safeTotal);
    }

    @NonNull
    public static String buildNotificationContent(@Nullable StopEntry nextStop, boolean allCompleted) {
        if (allCompleted) {
            return "✓ 行程全部打卡完成";
        }
        if (nextStop == null) {
            return "点击查看当前巡礼路线与站点清单";
        }
        String stopName = !nextStop.name.isEmpty()
                ? nextStop.name
                : (!nextStop.address.isEmpty() ? nextStop.address : "下一站");
        if (!nextStop.address.isEmpty() && !nextStop.address.equals(stopName)) {
            return "下一站：" + stopName + " · " + nextStop.address;
        }
        return "下一站：" + stopName;
    }

    @Nullable
    public static StopEntry findNextUncheckedStop(
            @Nullable List<StopEntry> stops,
            @Nullable Set<String> checkedKeys
    ) {
        if (stops == null || stops.isEmpty()) {
            return null;
        }
        for (StopEntry stop : stops) {
            if (stop == null) {
                continue;
            }
            if (checkedKeys == null || stop.stopKey.isEmpty() || !checkedKeys.contains(stop.stopKey)) {
                return stop;
            }
        }
        return null;
    }

    @NonNull
    public static String buildGeoNavigationUri(@Nullable StopEntry stop) {
        if (stop == null) {
            return "";
        }
        String label = !stop.name.isEmpty()
                ? stop.name
                : (!stop.address.isEmpty() ? stop.address : "目的地");
        if (stop.hasCoords && TravelDepartureHelper.isValidCoordinatePair(stop.latitude, stop.longitude)) {
            return String.format(
                    Locale.US,
                    "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                    stop.latitude,
                    stop.longitude,
                    stop.latitude,
                    stop.longitude,
                    encodeUriComponent(label)
            );
        }
        String query;
        if (!stop.name.isEmpty() && !stop.address.isEmpty() && !stop.address.equals(stop.name)) {
            query = stop.name + " " + stop.address;
        } else if (!stop.name.isEmpty()) {
            query = stop.name;
        } else {
            query = stop.address;
        }
        if (query.isEmpty()) {
            return "";
        }
        return "geo:0,0?q=" + encodeUriComponent(query);
    }

    public static void ensureNotificationChannel(@Nullable Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            NotificationManager manager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) {
                return;
            }
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("出发模式下在通知栏持续展示巡礼进度，支持一键导航与快捷打卡");
            channel.enableVibration(false);
            channel.setShowBadge(false);
            channel.setSound(null, null);
            channel.setLockscreenVisibility(NotificationCompat.VISIBILITY_PUBLIC);
            manager.createNotificationChannel(channel);
        } catch (Exception e) {
            Log.w(TAG, "Unable to create departure companion notification channel", e);
        }
    }

    public static boolean showOrUpdateNotification(
            @Nullable Context context,
            int planId,
            @Nullable String planName,
            @Nullable List<StopEntry> stops
    ) {
        if (context == null || planId <= 0) {
            return false;
        }
        Context appContext = context.getApplicationContext();
        Context safeContext = appContext != null ? appContext : context;
        List<StopEntry> validStops = filterNonNullStops(stops);
        String cleanPlanName = clean(planName);

        savePlanStopsSnapshot(safeContext, planId, cleanPlanName, validStops);
        if (!hasNotificationPermission(safeContext)) {
            return false;
        }

        TravelDepartureHelper departureHelper = new TravelDepartureHelper(safeContext);
        Set<String> checkedKeys = departureHelper.getCheckedStopKeys(planId);
        int total = validStops.size();
        int checked = countCheckedStops(validStops, checkedKeys);
        boolean allCompleted = total > 0 && checked >= total;
        StopEntry nextStop = allCompleted ? null : findNextUncheckedStop(validStops, checkedKeys);

        ensureNotificationChannel(safeContext);

        Intent contentIntent = ShareIntentHelper.buildQuickLaunchIntent(
                safeContext,
                ShareIntentHelper.TARGET_TRAVEL_PLAN,
                planId
        );
        PendingIntent contentPendingIntent = PendingIntent.getActivity(
                safeContext,
                REQUEST_CODE_CONTENT,
                contentIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String title = buildNotificationTitle(cleanPlanName, checked, total);
        String baseContent = buildNotificationContent(nextStop, allCompleted);
        String checklistSuffix = TravelChecklistHelper.formatNotificationSuffix(
                TravelChecklistHelper.loadSavedProgressIfExists(safeContext, planId)
        );
        String content = checklistSuffix.isEmpty()
                ? baseContent
                : (baseContent + " · " + checklistSuffix);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(safeContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_qs_pilgrim_tile)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(content))
                .setContentIntent(contentPendingIntent)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setSilent(true)
                .setOnlyAlertOnce(true);

        SharedPreferences prefs = getPrefs(safeContext);
        if (allCompleted) {
            clearCompanionActiveState(prefs);
            builder.setOngoing(false)
                    .setAutoCancel(true)
                    .setProgress(total, total, false);
        } else {
            saveCompanionActiveState(prefs, planId, cleanPlanName, validStops);
            builder.setOngoing(true)
                    .setAutoCancel(false);
            if (total > 0) {
                builder.setProgress(total, checked, false);
            }

            if (nextStop != null) {
                String geoUri = buildGeoNavigationUri(nextStop);
                Intent navIntent = new Intent(safeContext, DepartureNotificationReceiver.class);
                navIntent.setAction(DepartureNotificationReceiver.ACTION_NAVIGATE_NEXT);
                navIntent.putExtra(DepartureNotificationReceiver.EXTRA_PLAN_ID, planId);
                navIntent.putExtra(DepartureNotificationReceiver.EXTRA_STOP_KEY, nextStop.stopKey);
                navIntent.putExtra(DepartureNotificationReceiver.EXTRA_GEO_URI, geoUri);
                PendingIntent navPendingIntent = PendingIntent.getBroadcast(
                        safeContext,
                        REQUEST_CODE_NAVIGATE,
                        navIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                builder.addAction(0, "去导航", navPendingIntent);

                Intent checkInIntent = new Intent(safeContext, DepartureNotificationReceiver.class);
                checkInIntent.setAction(DepartureNotificationReceiver.ACTION_CHECKIN_NEXT);
                checkInIntent.putExtra(DepartureNotificationReceiver.EXTRA_PLAN_ID, planId);
                checkInIntent.putExtra(DepartureNotificationReceiver.EXTRA_STOP_KEY, nextStop.stopKey);
                PendingIntent checkInPendingIntent = PendingIntent.getBroadcast(
                        safeContext,
                        REQUEST_CODE_CHECKIN,
                        checkInIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                builder.addAction(0, "已打卡→下一站", checkInPendingIntent);
            }

            Intent stopIntent = new Intent(safeContext, DepartureNotificationReceiver.class);
            stopIntent.setAction(DepartureNotificationReceiver.ACTION_STOP_COMPANION);
            stopIntent.putExtra(DepartureNotificationReceiver.EXTRA_PLAN_ID, planId);
            PendingIntent stopPendingIntent = PendingIntent.getBroadcast(
                    safeContext,
                    REQUEST_CODE_STOP,
                    stopIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            builder.addAction(0, "结束伴随", stopPendingIntent);
        }

        try {
            NotificationManagerCompat.from(safeContext).notify(NOTIFICATION_ID, builder.build());
            return true;
        } catch (SecurityException e) {
            Log.w(TAG, "Missing notification permission when posting companion card", e);
            if (!allCompleted) {
                clearCompanionActiveState(prefs);
            }
            return false;
        } catch (Exception e) {
            Log.w(TAG, "Unable to post departure companion notification", e);
            return false;
        }
    }

    public static void stopCompanion(@Nullable Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        Context safeContext = appContext != null ? appContext : context;
        clearCompanionActiveState(getPrefs(safeContext));
        try {
            NotificationManagerCompat.from(safeContext).cancel(NOTIFICATION_ID);
        } catch (Exception e) {
            Log.w(TAG, "Unable to cancel departure companion notification", e);
        }
    }

    public static boolean markStopCheckedAndSync(
            @NonNull Context context,
            int planId,
            @NonNull String stopKey
    ) {
        String normalizedKey = clean(stopKey);
        if (planId <= 0 || normalizedKey.isEmpty()) {
            return false;
        }
        Context appContext = context.getApplicationContext();
        Context safeContext = appContext != null ? appContext : context;

        TravelDepartureHelper departureHelper = new TravelDepartureHelper(safeContext);
        if (!departureHelper.isStopChecked(planId, normalizedKey)) {
            departureHelper.setStopChecked(planId, normalizedKey, true);
        }

        List<StopEntry> planStops = loadStopsForPlan(safeContext, planId);
        String planName = getPlanNameForPlan(safeContext, planId);
        if (!planStops.isEmpty()) {
            Set<String> checkedKeys = departureHelper.getCheckedStopKeys(planId);
            int total = planStops.size();
            int checked = countCheckedStops(planStops, checkedKeys);
            StopEntry nextStop = findNextUncheckedStop(planStops, checkedKeys);
            String nextStopName = nextStop == null ? "" : nextStop.name;
            if (!planName.isEmpty()) {
                PilgrimShortcutHelper.syncActiveTravelPlanShortcut(
                        safeContext,
                        planId,
                        planName,
                        nextStopName,
                        checked,
                        total
                );
            }
        }

        if (isCompanionActiveForPlan(safeContext, planId)) {
            showOrUpdateNotification(safeContext, planId, planName, planStops);
        }

        PilgrimAppWidgetProvider.requestRefresh(safeContext);
        return true;
    }

    static int countCheckedStops(
            @Nullable List<StopEntry> stops,
            @Nullable Set<String> checkedKeys
    ) {
        if (stops == null || stops.isEmpty() || checkedKeys == null || checkedKeys.isEmpty()) {
            return 0;
        }
        int checked = 0;
        for (StopEntry stop : stops) {
            if (stop != null && !stop.stopKey.isEmpty() && checkedKeys.contains(stop.stopKey)) {
                checked++;
            }
        }
        return checked;
    }

    @NonNull
    static String serializeStops(@Nullable List<StopEntry> stops) {
        JsonArray array = new JsonArray();
        if (stops != null) {
            for (StopEntry stop : stops) {
                if (stop == null) {
                    continue;
                }
                JsonObject obj = new JsonObject();
                obj.addProperty("stopKey", stop.stopKey);
                obj.addProperty("name", stop.name);
                obj.addProperty("address", stop.address);
                obj.addProperty("latitude", stop.latitude);
                obj.addProperty("longitude", stop.longitude);
                obj.addProperty("hasCoords", stop.hasCoords);
                array.add(obj);
            }
        }
        return GSON.toJson(array);
    }

    @NonNull
    static List<StopEntry> deserializeStops(@Nullable String rawJson) {
        List<StopEntry> result = new ArrayList<>();
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return result;
        }
        try {
            JsonElement parsed = JsonParser.parseString(rawJson);
            if (parsed == null || !parsed.isJsonArray()) {
                return result;
            }
            JsonArray array = parsed.getAsJsonArray();
            for (JsonElement element : array) {
                if (element == null || !element.isJsonObject()) {
                    continue;
                }
                JsonObject obj = element.getAsJsonObject();
                String stopKey = readJsonString(obj, "stopKey");
                String name = readJsonString(obj, "name");
                String address = readJsonString(obj, "address");
                double latitude = readJsonDouble(obj, "latitude");
                double longitude = readJsonDouble(obj, "longitude");
                boolean hasCoords = readJsonBoolean(obj, "hasCoords");
                result.add(new StopEntry(stopKey, name, address, latitude, longitude, hasCoords));
            }
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
        return result;
    }

    private static void saveCompanionActiveState(
            @NonNull SharedPreferences prefs,
            int planId,
            @NonNull String planName,
            @NonNull List<StopEntry> stops
    ) {
        prefs.edit()
                .putBoolean(KEY_COMPANION_ENABLED, true)
                .putInt(KEY_COMPANION_ACTIVE_PLAN_ID, planId)
                .putString(KEY_COMPANION_ACTIVE_PLAN_NAME, planName)
                .putString(KEY_COMPANION_ACTIVE_STOPS_JSON, serializeStops(stops))
                .apply();
    }

    private static void clearCompanionActiveState(@NonNull SharedPreferences prefs) {
        prefs.edit()
                .putBoolean(KEY_COMPANION_ENABLED, false)
                .putInt(KEY_COMPANION_ACTIVE_PLAN_ID, 0)
                .remove(KEY_COMPANION_ACTIVE_PLAN_NAME)
                .remove(KEY_COMPANION_ACTIVE_STOPS_JSON)
                .apply();
    }

    @NonNull
    private static SharedPreferences getPrefs(@NonNull Context context) {
        return context.getSharedPreferences(PilgrimShortcutHelper.PREFS_NAME, Context.MODE_PRIVATE);
    }

    @NonNull
    private static List<StopEntry> filterNonNullStops(@Nullable List<StopEntry> stops) {
        List<StopEntry> result = new ArrayList<>();
        if (stops != null) {
            for (StopEntry stop : stops) {
                if (stop != null) {
                    result.add(stop);
                }
            }
        }
        return result;
    }

    @NonNull
    private static String encodeUriComponent(@NonNull String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
                    .replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return value;
        }
    }

    @NonNull
    private static String readJsonString(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return "";
        }
        try {
            return clean(el.getAsString());
        } catch (Exception ignored) {
            return "";
        }
    }

    private static double readJsonDouble(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return 0.0;
        }
        try {
            return el.getAsDouble();
        } catch (Exception ignored) {
            return 0.0;
        }
    }

    private static boolean readJsonBoolean(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return false;
        }
        try {
            return el.getAsBoolean();
        } catch (Exception ignored) {
            return false;
        }
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
