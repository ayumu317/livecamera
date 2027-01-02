package com.example.livecamera;

import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parses incoming Android system share intents (ACTION_SEND image/text) and
 * quick-launch shortcut/tile intents, safely materializes external shared URIs
 * into app-private storage, and manages S1 mobile-integration preferences.
 */
public final class ShareIntentHelper {

    private static final String TAG = "ShareIntentHelper";
    private static final long MAX_SHARED_IMAGE_BYTES = 32L * 1024L * 1024L;

    public static final String PREF_SHARE_AUTO_IDENTIFY = "share_auto_identify";
    public static final String PREF_RECENT_SCREENSHOT_BANNER = "recent_screenshot_banner";

    public static final String ACTION_QUICK_LAUNCH = "com.example.livecamera.action.QUICK_LAUNCH";
    public static final String EXTRA_LAUNCH_TARGET = "extra_quick_launch_target";
    public static final String EXTRA_TRAVEL_PLAN_ID = "extra_quick_launch_travel_plan_id";
    public static final String EXTRA_SOLAR_SPOT_NAME = "extra_quick_launch_solar_spot_name";
    public static final String EXTRA_SOLAR_TARGET_LAT = "extra_quick_launch_solar_lat";
    public static final String EXTRA_SOLAR_TARGET_LNG = "extra_quick_launch_solar_lng";
    private static final String EXTRA_HANDLED_ONCE = "extra_s1_incoming_intent_handled";

    public static final String TARGET_CAMERA = "camera";
    public static final String TARGET_DIARY = "diary";
    public static final String TARGET_AGENT = "agent";
    public static final String TARGET_TRAVEL_PLAN = "travel_plan";
    public static final String TARGET_SOLAR_CAMERA = "solar_camera";

    public static final class ParsedIncomingIntent {
        public enum Kind {
            NONE,
            SHARED_IMAGE,
            SHARED_IMAGE_BATCH,
            SHARED_TEXT,
            QUICK_LAUNCH
        }

        @NonNull
        public final Kind kind;
        @Nullable
        public final Uri sharedImageUri;
        @NonNull
        public final List<Uri> sharedImageUris;
        @NonNull
        public final String sharedTextPrompt;
        @NonNull
        public final String quickLaunchTarget;
        public final int travelPlanId;

        private ParsedIncomingIntent(
                @NonNull Kind kind,
                @Nullable Uri sharedImageUri,
                @Nullable List<Uri> sharedImageUris,
                @NonNull String sharedTextPrompt,
                @NonNull String quickLaunchTarget,
                int travelPlanId
        ) {
            this.kind = kind;
            this.sharedImageUri = sharedImageUri;
            if (sharedImageUris == null || sharedImageUris.isEmpty()) {
                this.sharedImageUris = Collections.emptyList();
            } else {
                this.sharedImageUris = Collections.unmodifiableList(new ArrayList<>(sharedImageUris));
            }
            this.sharedTextPrompt = sharedTextPrompt;
            this.quickLaunchTarget = quickLaunchTarget;
            this.travelPlanId = travelPlanId;
        }

        @NonNull
        public static ParsedIncomingIntent none() {
            return new ParsedIncomingIntent(Kind.NONE, null, Collections.emptyList(), "", "", 0);
        }

        @NonNull
        public static ParsedIncomingIntent sharedImage(@NonNull Uri uri) {
            return new ParsedIncomingIntent(Kind.SHARED_IMAGE, uri, Collections.singletonList(uri), "", "", 0);
        }

        @NonNull
        public static ParsedIncomingIntent sharedImageBatch(@NonNull List<Uri> uris) {
            List<Uri> clean = new ArrayList<>();
            for (Uri uri : uris) {
                if (uri != null) {
                    clean.add(uri);
                }
            }
            Uri first = clean.isEmpty() ? null : clean.get(0);
            return new ParsedIncomingIntent(Kind.SHARED_IMAGE_BATCH, first, clean, "", "", 0);
        }

        @NonNull
        public static ParsedIncomingIntent sharedText(@NonNull String prompt) {
            return new ParsedIncomingIntent(Kind.SHARED_TEXT, null, Collections.emptyList(), prompt, "", 0);
        }

        @NonNull
        public static ParsedIncomingIntent quickLaunch(@NonNull String target, int travelPlanId) {
            return new ParsedIncomingIntent(Kind.QUICK_LAUNCH, null, Collections.emptyList(), "", target, Math.max(0, travelPlanId));
        }
    }

    private ShareIntentHelper() {
    }

    public static boolean isAutoIdentifyOnShareEnabled(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME,
                Context.MODE_PRIVATE
        );
        return isAutoIdentifyOnShareEnabled(prefs);
    }

    public static boolean isAutoIdentifyOnShareEnabled(@Nullable SharedPreferences prefs) {
        return prefs != null && prefs.getBoolean(PREF_SHARE_AUTO_IDENTIFY, false);
    }

    public static void setAutoIdentifyOnShareEnabled(@Nullable SharedPreferences prefs, boolean enabled) {
        if (prefs == null) {
            return;
        }
        prefs.edit().putBoolean(PREF_SHARE_AUTO_IDENTIFY, enabled).apply();
    }

    public static boolean isRecentScreenshotBannerEnabled(@Nullable Context context) {
        if (context == null) {
            return true;
        }
        SharedPreferences prefs = context.getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME,
                Context.MODE_PRIVATE
        );
        return isRecentScreenshotBannerEnabled(prefs);
    }

    public static boolean isRecentScreenshotBannerEnabled(@Nullable SharedPreferences prefs) {
        return prefs == null || prefs.getBoolean(PREF_RECENT_SCREENSHOT_BANNER, true);
    }

    public static void setRecentScreenshotBannerEnabled(@Nullable SharedPreferences prefs, boolean enabled) {
        if (prefs == null) {
            return;
        }
        prefs.edit().putBoolean(PREF_RECENT_SCREENSHOT_BANNER, enabled).apply();
    }

    @NonNull
    public static Intent buildQuickLaunchIntent(
            @NonNull Context context,
            @NonNull String target,
            int travelPlanId
    ) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.setAction(ACTION_QUICK_LAUNCH);
        intent.putExtra(EXTRA_LAUNCH_TARGET, normalizeQuickLaunchTarget(target));
        if (travelPlanId > 0) {
            intent.putExtra(EXTRA_TRAVEL_PLAN_ID, travelPlanId);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return intent;
    }

    @NonNull
    public static Intent buildSolarCameraLaunchIntent(
            @NonNull Context context,
            @Nullable String spotName,
            double latitude,
            double longitude
    ) {
        Intent intent = buildQuickLaunchIntent(context, TARGET_SOLAR_CAMERA, 0);
        if (spotName != null && !spotName.trim().isEmpty()) {
            intent.putExtra(EXTRA_SOLAR_SPOT_NAME, spotName.trim());
        }
        if (PhotoExifMetadataHelper.isValidCoordinate(latitude, longitude)) {
            intent.putExtra(EXTRA_SOLAR_TARGET_LAT, latitude);
            intent.putExtra(EXTRA_SOLAR_TARGET_LNG, longitude);
        }
        return intent;
    }

    @NonNull
    public static Intent buildInternalBatchIdentifyIntent(
            @NonNull Context context,
            @NonNull List<Uri> photoUris
    ) {
        Intent intent = new Intent(context, MainActivity.class);
        ArrayList<Uri> clean = new ArrayList<>();
        for (Uri uri : photoUris) {
            if (uri != null && clean.size() < BatchIdentifyQueueHelper.MAX_BATCH_SIZE) {
                clean.add(uri);
            }
        }
        if (clean.size() == 1) {
            intent.setAction(Intent.ACTION_SEND);
            intent.setType("image/*");
            intent.putExtra(Intent.EXTRA_STREAM, clean.get(0));
        } else {
            intent.setAction(Intent.ACTION_SEND_MULTIPLE);
            intent.setType("image/*");
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, clean);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }

    @NonNull
    public static String normalizeQuickLaunchTarget(@Nullable String rawTarget) {
        if (rawTarget == null) {
            return "";
        }
        String normalized = rawTarget.trim().toLowerCase(Locale.US);
        if (TARGET_CAMERA.equals(normalized)
                || TARGET_DIARY.equals(normalized)
                || TARGET_AGENT.equals(normalized)
                || TARGET_TRAVEL_PLAN.equals(normalized)
                || TARGET_SOLAR_CAMERA.equals(normalized)) {
            return normalized;
        }
        return "";
    }

    public static boolean isShareImageMime(@Nullable String mimeType) {
        if (mimeType == null) {
            return false;
        }
        String normalized = mimeType.trim().toLowerCase(Locale.US);
        return normalized.startsWith("image/") || "*/*".equals(normalized);
    }

    public static boolean isShareTextMime(@Nullable String mimeType) {
        if (mimeType == null) {
            return false;
        }
        String normalized = mimeType.trim().toLowerCase(Locale.US);
        return normalized.startsWith("text/");
    }

    @NonNull
    public static String buildSharedTextAgentPrompt(@Nullable String subject, @Nullable String text) {
        String cleanSubject = subject == null ? "" : subject.trim();
        String cleanText = text == null ? "" : text.trim();
        String combined;
        if (!cleanSubject.isEmpty() && !cleanText.isEmpty() && !cleanText.contains(cleanSubject)) {
            combined = cleanSubject + "\n" + cleanText;
        } else if (!cleanText.isEmpty()) {
            combined = cleanText;
        } else {
            combined = cleanSubject;
        }
        if (combined.isEmpty()) {
            return "";
        }
        if (combined.length() > 1200) {
            combined = combined.substring(0, 1200).trim() + "…";
        }
        return "我从手机分享了这条巡礼/旅行线索，请帮我提取地点并规划巡礼建议：\n" + combined;
    }

    @NonNull
    public static ParsedIncomingIntent parseIncomingIntent(@Nullable Intent intent) {
        if (intent == null || intent.getBooleanExtra(EXTRA_HANDLED_ONCE, false)) {
            return ParsedIncomingIntent.none();
        }
        String action = intent.getAction();
        String quickTarget = normalizeQuickLaunchTarget(intent.getStringExtra(EXTRA_LAUNCH_TARGET));
        if (ACTION_QUICK_LAUNCH.equals(action) || !quickTarget.isEmpty()) {
            if (!quickTarget.isEmpty()) {
                int planId = intent.getIntExtra(EXTRA_TRAVEL_PLAN_ID, 0);
                return ParsedIncomingIntent.quickLaunch(quickTarget, planId);
            }
        }

        if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            String mimeType = intent.getType();
            if (mimeType == null || isShareImageMime(mimeType)) {
                List<Uri> sharedUris = extractSharedImageUris(intent, BatchIdentifyQueueHelper.MAX_BATCH_SIZE);
                if (sharedUris.size() == 1) {
                    return ParsedIncomingIntent.sharedImage(sharedUris.get(0));
                }
                if (sharedUris.size() >= 2) {
                    return ParsedIncomingIntent.sharedImageBatch(sharedUris);
                }
            }
        }

        if (Intent.ACTION_SEND.equals(action)) {
            String mimeType = intent.getType();
            Uri sharedImage = extractSharedImageUri(intent);
            if (sharedImage != null && (mimeType == null || isShareImageMime(mimeType))) {
                return ParsedIncomingIntent.sharedImage(sharedImage);
            }
            if (isShareTextMime(mimeType) || sharedImage == null) {
                CharSequence textSeq = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
                CharSequence subjectSeq = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT);
                String text = textSeq == null ? null : textSeq.toString();
                String subject = subjectSeq == null ? null : subjectSeq.toString();
                String prompt = buildSharedTextAgentPrompt(subject, text);
                if (!prompt.isEmpty()) {
                    return ParsedIncomingIntent.sharedText(prompt);
                }
            }
        }
        return ParsedIncomingIntent.none();
    }

    public static void clearHandledIntentExtras(@Nullable Intent intent) {
        if (intent == null) {
            return;
        }
        intent.putExtra(EXTRA_HANDLED_ONCE, true);
        intent.removeExtra(EXTRA_LAUNCH_TARGET);
        intent.removeExtra(EXTRA_TRAVEL_PLAN_ID);
        intent.removeExtra(EXTRA_SOLAR_SPOT_NAME);
        intent.removeExtra(EXTRA_SOLAR_TARGET_LAT);
        intent.removeExtra(EXTRA_SOLAR_TARGET_LNG);
    }

    @Nullable
    public static Uri extractSharedImageUri(@Nullable Intent intent) {
        if (intent == null) {
            return null;
        }
        Uri streamUri;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            streamUri = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
        } else {
            @SuppressWarnings("deprecation")
            Uri legacyUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            streamUri = legacyUri;
        }
        if (streamUri != null) {
            return streamUri;
        }
        ClipData clipData = intent.getClipData();
        if (clipData != null && clipData.getItemCount() > 0) {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                ClipData.Item item = clipData.getItemAt(i);
                if (item != null && item.getUri() != null) {
                    return item.getUri();
                }
            }
        }
        return null;
    }

    @NonNull
    public static List<Uri> extractSharedImageUris(@Nullable Intent intent, int maxCount) {
        List<Uri> result = new ArrayList<>();
        if (intent == null || maxCount <= 0) {
            return result;
        }
        Set<String> seen = new HashSet<>();
        ArrayList<Uri> streamUris;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            streamUris = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri.class);
        } else {
            @SuppressWarnings("deprecation")
            ArrayList<Uri> legacyUris = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            streamUris = legacyUris;
        }
        if (streamUris != null) {
            for (Uri uri : streamUris) {
                if (result.size() >= maxCount) {
                    break;
                }
                if (uri != null) {
                    String key = uri.toString();
                    if (key != null && !key.trim().isEmpty() && seen.add(key.trim())) {
                        result.add(uri);
                    }
                }
            }
        }
        if (result.size() < maxCount) {
            ClipData clipData = intent.getClipData();
            if (clipData != null && clipData.getItemCount() > 0) {
                for (int i = 0; i < clipData.getItemCount() && result.size() < maxCount; i++) {
                    ClipData.Item item = clipData.getItemAt(i);
                    Uri uri = item != null ? item.getUri() : null;
                    if (uri != null) {
                        String key = uri.toString();
                        if (key != null && !key.trim().isEmpty() && seen.add(key.trim())) {
                            result.add(uri);
                        }
                    }
                }
            }
        }
        return result;
    }

    /**
     * Copies an externally shared content:// URI into app-private capture storage and returns
     * an app-owned FileProvider URI so the image stays readable across rotations and restarts.
     */
    @Nullable
    public static Uri copySharedImageToPrivateCache(
            @NonNull Context context,
            @Nullable Uri sourceUri
    ) {
        if (sourceUri == null) {
            return null;
        }
        ContentResolver resolver = context.getContentResolver();
        if (resolver == null) {
            return null;
        }
        File targetFile = null;
        try {
            File captureDir = MainMediaBitmapHelper.getPrivateCaptureDirectory(context);
            targetFile = File.createTempFile("shared_", ".jpg", captureDir);
            long totalCopied = 0L;
            try (InputStream inputStream = PhotoExifMetadataHelper.openBestEffortOriginalInputStream(context, sourceUri);
                 FileOutputStream outputStream = new FileOutputStream(targetFile)) {
                if (inputStream == null) {
                    MainMediaBitmapHelper.deleteFileQuietly(targetFile);
                    return null;
                }
                byte[] buffer = new byte[8192];
                int read;
                while ((read = inputStream.read(buffer)) != -1) {
                    totalCopied += read;
                    if (totalCopied > MAX_SHARED_IMAGE_BYTES) {
                        Log.w(TAG, "Shared image exceeded 32MB safety cap");
                        MainMediaBitmapHelper.deleteFileQuietly(targetFile);
                        return null;
                    }
                    outputStream.write(buffer, 0, read);
                }
                outputStream.flush();
            }
            if (totalCopied <= 0L) {
                MainMediaBitmapHelper.deleteFileQuietly(targetFile);
                return null;
            }
            return FileProvider.getUriForFile(
                    context,
                    context.getPackageName() + ".fileprovider",
                    targetFile
            );
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Failed to materialize shared image uri", e);
            MainMediaBitmapHelper.deleteFileQuietly(targetFile);
            return null;
        }
    }
}
