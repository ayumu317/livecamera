package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Single foreground device location. Coordinates are WGS84; no address lookup. */
public interface DeviceLocationProvider {
    interface LocationCallback {
        void onSuccess(double latitude, double longitude, @Nullable String address);
        void onFailure(@NonNull String reason);
    }
    void startSingleLocation(@NonNull LocationCallback callback);
    void stop();
}
