package com.example.livecamera;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure tilt/compass math utilities and lifecycle-aware sensor controller for
 * {@link GhostOverlayCameraActivity}. Registers sensors only between {@code onResume}
 * and {@code onPause} with zero extra runtime permissions and zero background drain.
 */
public final class GhostCameraSensorHelper {

    public static final float LEVEL_TOLERANCE_DEGREES = 1.5f;

    private static final String[] COMPASS_SECTORS = {
            "正北", "东北", "正东", "东南", "正南", "西南", "正西", "西北"
    };

    private static final float ROLL_SMOOTH_ALPHA = 0.24f;
    private static final float AZIMUTH_SMOOTH_ALPHA = 0.20f;
    private static final long MIN_CALLBACK_INTERVAL_MS = 33L;

    public interface Callback {
        void onSensorUpdate(float rollDegrees, float azimuthDegrees, boolean hasCompass);
    }

    private GhostCameraSensorHelper() {
    }

    /**
     * Computes horizontal tilt roll angle in {@code [-90f, 90f]} from a gravity/accelerometer
     * vector in device coordinates. Returns {@code 0f} when held upright and level in portrait.
     */
    public static float computeRollDegrees(float ax, float ay, float az) {
        if (Float.isNaN(ax) || Float.isNaN(ay) || Float.isNaN(az)
                || Float.isInfinite(ax) || Float.isInfinite(ay) || Float.isInfinite(az)) {
            return 0f;
        }
        double yzMagnitude = Math.hypot(ay, az);
        if (Math.abs(ax) < 1e-6f && yzMagnitude < 1e-6) {
            return 0f;
        }
        float degrees = (float) Math.toDegrees(Math.atan2(ax, yzMagnitude));
        if (Float.isNaN(degrees) || Float.isInfinite(degrees)) {
            return 0f;
        }
        if (degrees > 90f) {
            return 90f;
        }
        if (degrees < -90f) {
            return -90f;
        }
        return Math.abs(degrees) < 1e-4f ? 0f : degrees;
    }

    /**
     * Returns {@code true} when the measured roll tilt is within the electronic level tolerance.
     */
    public static boolean isLevelAligned(float rollDegrees) {
        if (Float.isNaN(rollDegrees) || Float.isInfinite(rollDegrees)) {
            return false;
        }
        return Math.abs(rollDegrees) <= LEVEL_TOLERANCE_DEGREES;
    }

    /**
     * Wraps any azimuth angle cleanly into {@code [0f, 360f)}.
     */
    public static float normalizeAzimuthDegrees(float rawDegrees) {
        if (Float.isNaN(rawDegrees) || Float.isInfinite(rawDegrees)) {
            return 0f;
        }
        float normalized = rawDegrees % 360f;
        if (normalized < 0f) {
            normalized += 360f;
        }
        if (normalized >= 360f || normalized == -0f) {
            return 0f;
        }
        return normalized;
    }

    /**
     * Shortest-arc exponential moving average for circular angles in degrees,
     * cleanly handling {@code 359° <-> 1°} wraparound without jumping across 180°.
     */
    public static float smoothAngleDegrees(float previousDegrees, float targetDegrees, float alpha) {
        float prev = normalizeAzimuthDegrees(previousDegrees);
        float target = normalizeAzimuthDegrees(targetDegrees);
        float clampedAlpha;
        if (Float.isNaN(alpha) || Float.isInfinite(alpha)) {
            clampedAlpha = 0f;
        } else {
            clampedAlpha = Math.max(0f, Math.min(1f, alpha));
        }
        float shortestDelta = ((target - prev + 540f) % 360f) - 180f;
        return normalizeAzimuthDegrees(prev + clampedAlpha * shortestDelta);
    }

    /**
     * Formats an azimuth degree into one of 8 Chinese cardinal/intercardinal directions
     * paired with its rounded integer degree (e.g. {@code "正北 0°"}, {@code "东南 132°"}).
     */
    @NonNull
    public static String formatCompassDirection(float azimuthDegrees) {
        float normalized = normalizeAzimuthDegrees(azimuthDegrees);
        int rounded = Math.round(normalized) % 360;
        if (rounded < 0) {
            rounded += 360;
        }
        int sectorIndex = ((int) Math.floor((rounded + 22.5d) / 45.0d)) % COMPASS_SECTORS.length;
        return COMPASS_SECTORS[sectorIndex] + " " + rounded + "°";
    }

    /**
     * Lifecycle-aware sensor listener controller. Uses {@link Sensor#TYPE_ROTATION_VECTOR}
     * with automatic fallback to {@link Sensor#TYPE_ACCELEROMETER} + {@link Sensor#TYPE_MAGNETIC_FIELD}.
     */
    public static final class SensorListener implements SensorEventListener {

        @Nullable
        private SensorManager sensorManager;
        @Nullable
        private Callback callback;
        private boolean started = false;
        private boolean usingRotationVector = false;

        private final float[] rotationMatrix = new float[9];
        private final float[] remappedMatrix = new float[9];
        private final float[] orientationAngles = new float[3];
        private final float[] lastAccel = new float[3];
        private final float[] lastMagnet = new float[3];
        private boolean hasAccel = false;
        private boolean hasMagnet = false;

        private boolean hasSmoothedRoll = false;
        private float smoothedRoll = 0f;
        private boolean hasSmoothedAzimuth = false;
        private float smoothedAzimuth = 0f;
        private long lastDispatchUptimeMs = 0L;

        public void start(@NonNull Context context, @NonNull Callback listenerCallback) {
            stop();
            SensorManager manager = (SensorManager) context.getApplicationContext()
                    .getSystemService(Context.SENSOR_SERVICE);
            if (manager == null) {
                return;
            }
            this.sensorManager = manager;
            this.callback = listenerCallback;
            resetState();

            Sensor rotationVector = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rotationVector != null) {
                boolean registered = manager.registerListener(
                        this,
                        rotationVector,
                        SensorManager.SENSOR_DELAY_UI
                );
                if (registered) {
                    usingRotationVector = true;
                    started = true;
                    return;
                }
            }

            usingRotationVector = false;
            Sensor accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            Sensor magnetometer = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
            boolean registeredAny = false;
            if (accelerometer != null) {
                registeredAny |= manager.registerListener(
                        this,
                        accelerometer,
                        SensorManager.SENSOR_DELAY_UI
                );
            }
            if (magnetometer != null) {
                registeredAny |= manager.registerListener(
                        this,
                        magnetometer,
                        SensorManager.SENSOR_DELAY_UI
                );
            }
            started = registeredAny;
            if (!started) {
                this.sensorManager = null;
                this.callback = null;
            }
        }

        public void stop() {
            if (sensorManager != null) {
                try {
                    sensorManager.unregisterListener(this);
                } catch (RuntimeException ignored) {
                    // Best-effort cleanup during Activity pause/destroy
                }
            }
            started = false;
            usingRotationVector = false;
            sensorManager = null;
            callback = null;
            resetState();
        }

        private void resetState() {
            hasAccel = false;
            hasMagnet = false;
            hasSmoothedRoll = false;
            smoothedRoll = 0f;
            hasSmoothedAzimuth = false;
            smoothedAzimuth = 0f;
            lastDispatchUptimeMs = 0L;
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            if (!started || callback == null || event == null || event.sensor == null || event.values == null) {
                return;
            }
            int sensorType = event.sensor.getType();
            if (usingRotationVector && sensorType == Sensor.TYPE_ROTATION_VECTOR) {
                if (event.values.length < 3) {
                    return;
                }
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
                float rawRoll = computeRollDegrees(rotationMatrix[6], rotationMatrix[7], rotationMatrix[8]);
                float rawAzimuth = extractCameraAzimuthFromRotationMatrix(rotationMatrix);
                updateAndEmit(rawRoll, rawAzimuth, true);
                return;
            }

            if (sensorType == Sensor.TYPE_ACCELEROMETER && event.values.length >= 3) {
                System.arraycopy(event.values, 0, lastAccel, 0, 3);
                hasAccel = true;
            } else if (sensorType == Sensor.TYPE_MAGNETIC_FIELD && event.values.length >= 3) {
                System.arraycopy(event.values, 0, lastMagnet, 0, 3);
                hasMagnet = true;
            } else {
                return;
            }

            if (!hasAccel) {
                return;
            }
            float rawRoll = computeRollDegrees(lastAccel[0], lastAccel[1], lastAccel[2]);
            boolean hasCompass = false;
            float rawAzimuth = smoothedAzimuth;
            if (hasMagnet && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                rawAzimuth = extractCameraAzimuthFromRotationMatrix(rotationMatrix);
                hasCompass = true;
            }
            updateAndEmit(rawRoll, rawAzimuth, hasCompass);
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
            // No-op
        }

        private float extractCameraAzimuthFromRotationMatrix(@NonNull float[] matrix) {
            // When the phone is held upright for photography, remap Y' = -Z (back camera lens direction)
            // so azimuth reflects where the camera points without gimbal lock.
            if (Math.abs(matrix[8]) < 0.85f
                    && SensorManager.remapCoordinateSystem(
                            matrix,
                            SensorManager.AXIS_X,
                            SensorManager.AXIS_MINUS_Z,
                            remappedMatrix
                    )) {
                SensorManager.getOrientation(remappedMatrix, orientationAngles);
            } else {
                SensorManager.getOrientation(matrix, orientationAngles);
            }
            return normalizeAzimuthDegrees((float) Math.toDegrees(orientationAngles[0]));
        }

        private void updateAndEmit(float rawRoll, float rawAzimuth, boolean hasCompass) {
            if (!hasSmoothedRoll) {
                smoothedRoll = rawRoll;
                hasSmoothedRoll = true;
            } else {
                smoothedRoll = smoothedRoll + ROLL_SMOOTH_ALPHA * (rawRoll - smoothedRoll);
            }

            if (hasCompass) {
                if (!hasSmoothedAzimuth) {
                    smoothedAzimuth = normalizeAzimuthDegrees(rawAzimuth);
                    hasSmoothedAzimuth = true;
                } else {
                    smoothedAzimuth = smoothAngleDegrees(smoothedAzimuth, rawAzimuth, AZIMUTH_SMOOTH_ALPHA);
                }
            }

            long now = SystemClock.uptimeMillis();
            if (lastDispatchUptimeMs != 0L && now - lastDispatchUptimeMs < MIN_CALLBACK_INTERVAL_MS) {
                return;
            }
            lastDispatchUptimeMs = now;
            Callback target = callback;
            if (target != null) {
                target.onSensorUpdate(smoothedRoll, smoothedAzimuth, hasCompass);
            }
        }
    }
}
