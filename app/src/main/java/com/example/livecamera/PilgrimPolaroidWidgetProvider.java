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
 * 2x2 Home Screen Polaroid Frame App Widget showcasing pilgrimage diary photos
 * with tap-to-cycle badge and quick launch to Diary or Camera.
 */
public class PilgrimPolaroidWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "PilgrimPolaroidWidget";

    public static final String ACTION_NEXT_POLAROID =
            "com.example.livecamera.action.NEXT_POLAROID_PHOTO";

    private static final int REQUEST_CODE_OPEN = 4301;
    private static final int REQUEST_CODE_NEXT = 4302;

    private static final int MAX_PHOTO_EDGE_PX = 280;
    private static final float PHOTO_CORNER_RADIUS_RATIO = 0.08f;

    @Override
    public void onReceive(@NonNull Context context, @NonNull Intent intent) {
        if (intent != null && ACTION_NEXT_POLAROID.equals(intent.getAction())) {
            try {
                PilgrimPolaroidWidgetHelper.advanceIndex(context);
                requestRefresh(context);
            } catch (Exception e) {
                Log.w(TAG, "Unable to cycle polaroid photo", e);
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
            PilgrimPolaroidWidgetHelper.PolaroidState state =
                    PilgrimPolaroidWidgetHelper.resolveCurrentState(context);
            RemoteViews remoteViews = buildRemoteViews(context, state);
            for (int widgetId : appWidgetIds) {
                appWidgetManager.updateAppWidget(widgetId, remoteViews);
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to update polaroid widget", e);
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
            PilgrimPolaroidWidgetHelper.PolaroidState state =
                    PilgrimPolaroidWidgetHelper.resolveCurrentState(context);
            RemoteViews remoteViews = buildRemoteViews(context, state);
            appWidgetManager.updateAppWidget(appWidgetId, remoteViews);
        } catch (Exception e) {
            Log.w(TAG, "Unable to refresh resized polaroid widget", e);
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
            ComponentName component = new ComponentName(safeContext, PilgrimPolaroidWidgetProvider.class);
            int[] widgetIds = manager.getAppWidgetIds(component);
            if (widgetIds == null || widgetIds.length == 0) {
                return;
            }
            PilgrimPolaroidWidgetHelper.PolaroidState state =
                    PilgrimPolaroidWidgetHelper.resolveCurrentState(safeContext);
            RemoteViews remoteViews = buildRemoteViews(safeContext, state);
            manager.updateAppWidget(widgetIds, remoteViews);
        } catch (Exception e) {
            Log.w(TAG, "Unable to request polaroid widget refresh", e);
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
            Log.w(TAG, "Unable to query pin polaroid widget support", e);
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
            ComponentName provider = new ComponentName(safeContext, PilgrimPolaroidWidgetProvider.class);
            return manager.requestPinAppWidget(provider, null, null);
        } catch (Exception e) {
            Log.w(TAG, "Unable to request pinning polaroid widget", e);
            return false;
        }
    }

    @NonNull
    static RemoteViews buildRemoteViews(
            @NonNull Context context,
            @NonNull PilgrimPolaroidWidgetHelper.PolaroidState state
    ) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_pilgrim_polaroid);

        boolean dark = state.isDarkTheme;
        int accentColor = resolveAccentColor(dark, state.themeKey);
        int titleColor = dark ? Color.parseColor("#F2F5FF") : Color.parseColor("#181D31");
        int metaColor = dark ? Color.parseColor("#A5B1D4") : Color.parseColor("#64708D");
        int pillTextColor = dark ? Color.parseColor("#E8EEFF") : Color.parseColor("#232B45");
        int frameBgRes = dark ? R.drawable.bg_polaroid_frame_dark : R.drawable.bg_polaroid_frame_light;
        int pillBgRes = dark ? R.drawable.bg_polaroid_cycle_pill_dark : R.drawable.bg_polaroid_cycle_pill_light;

        views.setInt(R.id.layoutPolaroidRoot, "setBackgroundResource", frameBgRes);
        views.setInt(R.id.btnPolaroidNext, "setBackgroundResource", pillBgRes);

        views.setTextViewText(R.id.tvPolaroidTitle, state.title);
        views.setTextViewText(R.id.tvPolaroidMeta, PilgrimPolaroidWidgetHelper.buildMetaLine(state));
        views.setTextColor(R.id.tvPolaroidTitle, titleColor);
        views.setTextColor(R.id.tvPolaroidMeta, metaColor);

        Bitmap photoBitmap = decodeRoundedPolaroidBitmap(context, state.photoUri);
        if (photoBitmap != null) {
            views.setImageViewBitmap(R.id.ivPolaroidPhoto, photoBitmap);
            views.setViewVisibility(R.id.ivPolaroidPlaceholder, View.GONE);
        } else {
            views.setImageViewResource(R.id.ivPolaroidPhoto, R.drawable.bg_widget_cover_placeholder);
            views.setImageViewResource(
                    R.id.ivPolaroidPlaceholder,
                    state.hasContent ? R.drawable.ic_diary_book : R.drawable.ic_camera_shutter
            );
            views.setInt(R.id.ivPolaroidPlaceholder, "setColorFilter", accentColor);
            views.setViewVisibility(R.id.ivPolaroidPlaceholder, View.VISIBLE);
        }

        if (state.totalCount > 1) {
            views.setViewVisibility(R.id.btnPolaroidNext, View.VISIBLE);
            views.setTextViewText(R.id.tvPolaroidIndex, (state.currentIndex + 1) + "/" + state.totalCount);
            views.setTextColor(R.id.tvPolaroidIndex, pillTextColor);
            views.setInt(R.id.ivPolaroidNextIcon, "setColorFilter", accentColor);

            Intent nextIntent = new Intent(context, PilgrimPolaroidWidgetProvider.class);
            nextIntent.setAction(ACTION_NEXT_POLAROID);
            PendingIntent nextPendingIntent = PendingIntent.getBroadcast(
                    context,
                    REQUEST_CODE_NEXT,
                    nextIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.btnPolaroidNext, nextPendingIntent);
        } else {
            views.setViewVisibility(R.id.btnPolaroidNext, View.GONE);
        }

        String launchTarget = state.hasContent
                ? ShareIntentHelper.TARGET_DIARY
                : ShareIntentHelper.TARGET_CAMERA;
        Intent openIntent = ShareIntentHelper.buildQuickLaunchIntent(context, launchTarget, 0);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.layoutPolaroidRoot, openPendingIntent);
        views.setOnClickPendingIntent(R.id.ivPolaroidPhoto, openPendingIntent);
        views.setOnClickPendingIntent(R.id.layoutPolaroidChin, openPendingIntent);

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

    @Nullable
    private static Bitmap decodeRoundedPolaroidBitmap(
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
            decodeOptions.inSampleSize = calculateSampleSize(
                    bounds.outWidth,
                    bounds.outHeight,
                    MAX_PHOTO_EDGE_PX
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
            int outputEdge = Math.max(1, Math.min(MAX_PHOTO_EDGE_PX, minEdge));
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
            float cornerRadius = outputEdge * PHOTO_CORNER_RADIUS_RATIO;
            canvas.drawRoundRect(
                    new RectF(0f, 0f, outputEdge, outputEdge),
                    cornerRadius,
                    cornerRadius,
                    paint
            );
            return rounded;
        } catch (Exception | OutOfMemoryError e) {
            Log.w(TAG, "Unable to decode polaroid photo bitmap safely", e);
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

    private static int calculateSampleSize(int width, int height, int maxEdge) {
        int inSampleSize = 1;
        int minDim = Math.min(width, height);
        while (minDim / (inSampleSize * 2) >= maxEdge) {
            inSampleSize *= 2;
        }
        return Math.max(1, inSampleSize);
    }
}
