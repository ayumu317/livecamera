package com.example.livecamera;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

/** No vendor key or Google Play services needed. Never blocks recognition. */
public final class NativeLocationHelper implements DeviceLocationProvider {
    private final Context context;
    private final LocationManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final long timeoutMs;
    private int generation;
    private CancellationSignal cancellation;
    private LocationListener listener;
    private Runnable timeout;
    private LocationCallback activeCallback;

    public NativeLocationHelper(@NonNull Context context) { this(context, 20_000L); }
    NativeLocationHelper(@NonNull Context context, long timeoutMs) {
        this.context = context.getApplicationContext();
        this.manager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
        this.timeoutMs = timeoutMs;
    }

    @Override public void startSingleLocation(@NonNull LocationCallback callback) {
        handler.post(() -> start(callback));
    }
    @Override public void stop() { handler.post(this::clear); }

    @SuppressWarnings("MissingPermission")
    private void start(LocationCallback callback) {
        clear();
        boolean fine = permitted(Manifest.permission.ACCESS_FINE_LOCATION);
        boolean coarse = permitted(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (!fine && !coarse) { callback.onFailure("未授予定位权限，可继续识别或地图名称搜索"); return; }
        if (manager == null) { callback.onFailure("设备定位不可用"); return; }
        try {
            String provider = fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    ? LocationManager.GPS_PROVIDER
                    : manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                    ? LocationManager.NETWORK_PROVIDER : null;
            if (provider == null) { callback.onFailure("请开启系统定位，或直接使用地图名称搜索"); return; }
            int request = generation;
            activeCallback = callback;
            timeout = () -> fail(request, "定位超时，请在开阔处重试；仍可使用地图搜索");
            handler.postDelayed(timeout, timeoutMs);
            if (Build.VERSION.SDK_INT >= 30) {
                cancellation = new CancellationSignal();
                manager.getCurrentLocation(provider, cancellation, ContextCompat.getMainExecutor(context),
                        location -> complete(request, location));
            } else {
                listener = new LocationListener() {
                    @Override public void onLocationChanged(@NonNull Location location) { complete(request, location); }
                    @Override public void onProviderDisabled(@NonNull String name) { fail(request, "系统定位已关闭"); }
                    @Override public void onProviderEnabled(@NonNull String name) { }
                    @Override public void onStatusChanged(String name, int status, Bundle extras) { }
                };
                manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper());
            }
        } catch (RuntimeException error) { fail(generation, "无法获取设备位置，请检查系统定位和权限"); }
    }

    private void complete(int request, @Nullable Location location) {
        if (request != generation || activeCallback == null) return;
        if (location == null) { fail(request, "未获取到当前位置，可继续地图搜索"); return; }
        if (!usable(location.getLatitude(), location.getLongitude(), location.hasAccuracy()
                ? location.getAccuracy() : Float.MAX_VALUE,
                android.os.SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos())) {
            fail(request, "定位精度不足或位置已过期，可继续地图搜索"); return;
        }
        LocationCallback callback = activeCallback;
        clear();
        callback.onSuccess(location.getLatitude(), location.getLongitude(), null);
    }

    static boolean usable(double latitude, double longitude, float accuracy, long ageNanos) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
                && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180
                && Float.isFinite(accuracy) && accuracy >= 0 && accuracy <= 1_000
                && ageNanos >= 0 && ageNanos <= 120_000_000_000L;
    }

    private boolean permitted(String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }
    private void fail(int request, String reason) {
        if (request != generation || activeCallback == null) return;
        LocationCallback callback = activeCallback;
        clear();
        callback.onFailure(reason);
    }
    private void clear() {
        generation++;
        activeCallback = null;
        if (timeout != null) { handler.removeCallbacks(timeout); timeout = null; }
        if (cancellation != null) { cancellation.cancel(); cancellation = null; }
        if (listener != null && manager != null) {
            try { manager.removeUpdates(listener); } catch (RuntimeException ignored) { }
            listener = null;
        }
    }
}
