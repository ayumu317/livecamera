package com.example.livecamera;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 4x2 Home Screen App Widget displaying active travel progress, latest pilgrimage
 * footprint, or first-run guidance with quick-launch pills for camera, diary, and agent.
 */
public class PilgrimAppWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "PilgrimAppWidget";

    private static final int REQUEST_CODE_HEADER = 4201;
    private static final int REQUEST_CODE_CAMERA = 4202;
    private static final int REQUEST_CODE_DIARY = 4203;
    private static final int REQUEST_CODE_AGENT = 4204;

    private static final int MAX_COVER_EDGE_PX = 240;
    private static final float COVER_CORNER_RADIUS_RATIO = 0.22f;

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
            PilgrimWidgetStateHelper.WidgetState state =
                    PilgrimWidgetStateHelper.resolveCurrentState(context);
            RemoteViews remoteViews = buildRemoteViews(context, state);
            for (int widgetId : appWidgetIds) {
                appWidgetManager.updateAppWidget(widgetId, remoteViews);
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to update home screen widget", e);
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
            PilgrimWidgetStateHelper.WidgetState state =
                    PilgrimWidgetStateHelper.resolveCurrentState(context);
            RemoteViews remoteViews = buildRemoteViews(context, state);
            appWidgetManager.updateAppWidget(appWidgetId, remoteViews);
        } catch (Exception e) {
            Log.w(TAG, "Unable to refresh resized home screen widget", e);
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
            if (manager != null) {
                ComponentName component = new ComponentName(safeContext, PilgrimAppWidgetProvider.class);
                int[] widgetIds = manager.getAppWidgetIds(component);
                if (widgetIds != null && widgetIds.length > 0) {
                    PilgrimWidgetStateHelper.WidgetState state =
                            PilgrimWidgetStateHelper.resolveCurrentState(safeContext);
                    RemoteViews remoteViews = buildRemoteViews(safeContext, state);
                    manager.updateAppWidget(widgetIds, remoteViews);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to request widget refresh", e);
        }
        PilgrimPolaroidWidgetProvider.requestRefresh(safeContext);
        PilgrimSolarWidgetProvider.requestRefresh(safeContext);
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
            Log.w(TAG, "Unable to query pin widget support", e);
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
            ComponentName provider = new ComponentName(safeContext, PilgrimAppWidgetProvider.class);
            return manager.requestPinAppWidget(provider, null, null);
        } catch (Exception e) {
            Log.w(TAG, "Unable to request pinning home screen widget", e);
            return false;
        }
    }

    @NonNull
    static RemoteViews buildRemoteViews(
            @NonNull Context context,
            @NonNull PilgrimWidgetStateHelper.WidgetState state
    ) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_pilgrim_journey);

        boolean dark = state.isDarkTheme;
        int accentColor = resolveAccentColor(dark, state.themeKey);
        int titleColor = dark ? Color.parseColor("#F2F5FF") : Color.parseColor("#181D31");
        int subtitleColor = dark ? Color.parseColor("#A5B1D4") : Color.parseColor("#56627F");
        int pillTextColor = dark ? Color.parseColor("#E8EEFF") : Color.parseColor("#232B45");
        int rootBgRes = dark ? R.drawable.bg_widget_glass_dark : R.drawable.bg_widget_glass_light;
        int pillBgRes = dark ? R.drawable.bg_widget_pill_dark : R.drawable.bg_widget_pill_light;

        views.setInt(R.id.layoutWidgetRoot, "setBackgroundResource", rootBgRes);
        views.setInt(R.id.btnWidgetCamera, "setBackgroundResource", pillBgRes);
        views.setInt(R.id.btnWidgetDiary, "setBackgroundResource", pillBgRes);
        views.setInt(R.id.btnWidgetAgent, "setBackgroundResource", pillBgRes);

        views.setTextViewText(R.id.tvWidgetEyebrow, state.eyebrow);
        views.setTextViewText(R.id.tvWidgetTitle, state.title);
        views.setTextViewText(R.id.tvWidgetSubtitle, state.subtitle);

        views.setTextColor(R.id.tvWidgetEyebrow, accentColor);
        views.setTextColor(R.id.tvWidgetTitle, titleColor);
        views.setTextColor(R.id.tvWidgetSubtitle, subtitleColor);
        views.setTextColor(R.id.tvWidgetProgressText, accentColor);

        views.setTextColor(R.id.tvWidgetCameraLabel, pillTextColor);
        views.setTextColor(R.id.tvWidgetDiaryLabel, pillTextColor);
        views.setTextColor(R.id.tvWidgetAgentLabel, pillTextColor);

        views.setInt(R.id.ivWidgetCameraIcon, "setColorFilter", accentColor);
        views.setInt(R.id.ivWidgetDiaryIcon, "setColorFilter", accentColor);
        views.setInt(R.id.ivWidgetAgentIcon, "setColorFilter", accentColor);

        if (state.mode == PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP) {
            views.setViewVisibility(R.id.layoutWidgetProgress, View.VISIBLE);
            views.setTextViewText(R.id.tvWidgetProgressText, state.progressText);
            views.setProgressBar(R.id.pbWidgetProgress, 100, state.progressPercent, false);
        } else {
            views.setViewVisibility(R.id.layoutWidgetProgress, View.GONE);
        }

        Bitmap coverBitmap = decodeRoundedCoverBitmap(context, state.photoUri);
        if (coverBitmap != null) {
            views.setImageViewBitmap(R.id.ivWidgetCover, coverBitmap);
            views.setViewVisibility(R.id.ivWidgetCoverIcon, View.GONE);
        } else {
            views.setImageViewResource(R.id.ivWidgetCover, R.drawable.bg_widget_cover_placeholder);
            views.setImageViewResource(R.id.ivWidgetCoverIcon, resolveFallbackCoverIcon(state.mode));
            views.setInt(R.id.ivWidgetCoverIcon, "setColorFilter", accentColor);
            views.setViewVisibility(R.id.ivWidgetCoverIcon, View.VISIBLE);
        }

        PendingIntent headerPendingIntent = buildQuickLaunchPendingIntent(
                context,
                REQUEST_CODE_HEADER,
                resolveHeaderLaunchTarget(state.mode),
                state.mode == PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP ? state.planId : 0
        );
        views.setOnClickPendingIntent(R.id.layoutWidgetHeader, headerPendingIntent);
        views.setOnClickPendingIntent(R.id.ivWidgetCover, headerPendingIntent);

        views.setOnClickPendingIntent(
                R.id.btnWidgetCamera,
                buildQuickLaunchPendingIntent(context, REQUEST_CODE_CAMERA, ShareIntentHelper.TARGET_CAMERA, 0)
        );
        views.setOnClickPendingIntent(
                R.id.btnWidgetDiary,
                buildQuickLaunchPendingIntent(context, REQUEST_CODE_DIARY, ShareIntentHelper.TARGET_DIARY, 0)
        );
        views.setOnClickPendingIntent(
                R.id.btnWidgetAgent,
                buildQuickLaunchPendingIntent(context, REQUEST_CODE_AGENT, ShareIntentHelper.TARGET_AGENT, 0)
        );

        return views;
    }

    @NonNull
    private static PendingIntent buildQuickLaunchPendingIntent(
            @NonNull Context context,
            int requestCode,
            @NonNull String target,
            int travelPlanId
    ) {
        Intent launchIntent = ShareIntentHelper.buildQuickLaunchIntent(context, target, travelPlanId);
        return PendingIntent.getActivity(
                context,
                requestCode,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    @NonNull
    private static String resolveHeaderLaunchTarget(@NonNull PilgrimWidgetStateHelper.Mode mode) {
        if (mode == PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP) {
            return ShareIntentHelper.TARGET_TRAVEL_PLAN;
        }
        if (mode == PilgrimWidgetStateHelper.Mode.RECENT_FOOTPRINT) {
            return ShareIntentHelper.TARGET_DIARY;
        }
        return ShareIntentHelper.TARGET_CAMERA;
    }

    private static int resolveFallbackCoverIcon(@NonNull PilgrimWidgetStateHelper.Mode mode) {
        if (mode == PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP) {
            return R.drawable.ic_route_plan;
        }
        if (mode == PilgrimWidgetStateHelper.Mode.RECENT_FOOTPRINT) {
            return R.drawable.ic_diary_book;
        }
        return R.drawable.ic_sparkles_auto;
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

    @Nullable
    private static Bitmap decodeRoundedCoverBitmap(
            @NonNull Context context,
            @Nullable String rawPhotoUri
    ) {
        if (rawPhotoUri == null || rawPhotoUri.trim().isEmpty()) {
            return null;
        }
        Uri parsedUri = parseLocalPhotoUri(rawPhotoUri.trim());
        if (parsedUri == null) {
            return null;
        }

        Bitmap decoded = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream boundsStream = openLocalUriStream(context, parsedUri)) {
                if (boundsStream == null) {
                    return null;
                }
                BitmapFactory.decodeStream(boundsStream, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }

            BitmapFactory.Options decodeOptions = new BitmapFactory.Options();
            decodeOptions.inPreferredConfig = Bitmap.Config.ARGB_8888;
            decodeOptions.inSampleSize = calculateCoverSampleSize(
                    bounds.outWidth,
                    bounds.outHeight,
                    MAX_COVER_EDGE_PX
            );

            try (InputStream pixelStream = openLocalUriStream(context, parsedUri)) {
                if (pixelStream == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(pixelStream, null, decodeOptions);
            }
            if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
                return null;
            }

            int minEdge = Math.min(decoded.getWidth(), decoded.getHeight());
            int outputEdge = Math.max(1, Math.min(MAX_COVER_EDGE_PX, minEdge));
            Bitmap rounded = Bitmap.createBitmap(outputEdge, outputEdge, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(rounded);

            BitmapShader shader = new BitmapShader(decoded, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix shaderMatrix = new Matrix();
            float scale = (float) outputEdge / (float) minEdge;
            float dx = (outputEdge - decoded.getWidth() * scale) * 0.5f;
            float dy = (outputEdge - decoded.getHeight() * scale) * 0.5f;
            shaderMatrix.setScale(scale, scale);
            shaderMatrix.postTranslate(dx, dy);
            shader.setLocalMatrix(shaderMatrix);

            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setShader(shader);
            float cornerRadius = outputEdge * COVER_CORNER_RADIUS_RATIO;
            canvas.drawRoundRect(
                    new RectF(0f, 0f, outputEdge, outputEdge),
                    cornerRadius,
                    cornerRadius,
                    paint
            );
            return rounded;
        } catch (Exception | OutOfMemoryError e) {
            Log.w(TAG, "Unable to decode widget cover bitmap safely", e);
            return null;
        } finally {
            if (decoded != null && !decoded.isRecycled()) {
                decoded.recycle();
            }
        }
    }

    @Nullable
    private static Uri parseLocalPhotoUri(@NonNull String rawUri) {
        if (rawUri.startsWith("/")) {
            return Uri.fromFile(new File(rawUri));
        }
        try {
            Uri uri = Uri.parse(rawUri);
            String scheme = uri.getScheme();
            if ("file".equalsIgnoreCase(scheme)
                    || "content".equalsIgnoreCase(scheme)
                    || "android.resource".equalsIgnoreCase(scheme)) {
                return uri;
            }
            return null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    private static InputStream openLocalUriStream(@NonNull Context context, @NonNull Uri uri)
            throws IOException {
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            String path = uri.getPath();
            if (path == null || path.trim().isEmpty()) {
                return null;
            }
            File file = new File(path);
            if (!file.exists() || !file.isFile() || !file.canRead()) {
                return null;
            }
            return new FileInputStream(file);
        }
        if (context.getContentResolver() == null) {
            return null;
        }
        return context.getContentResolver().openInputStream(uri);
    }

    private static int calculateCoverSampleSize(int width, int height, int maxEdge) {
        int inSampleSize = 1;
        int minDim = Math.min(width, height);
        while (minDim / (inSampleSize * 2) >= maxEdge) {
            inSampleSize *= 2;
        }
        return Math.max(1, inSampleSize);
    }
}
