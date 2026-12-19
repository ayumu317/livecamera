package com.example.livecamera;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure passport statistics calculator for Pilgrim Diary check-ins plus
 * a dark fullscreen pinch-zoom photo lightbox helper.
 */
public final class PilgrimPassportHelper {

    public static final int DEFAULT_MAX_TOP_WORKS = 8;
    public static final float LIGHTBOX_MIN_SCALE = 1.0f;
    public static final float LIGHTBOX_MAX_SCALE = 3.0f;
    public static final float LIGHTBOX_DOUBLE_TAP_SCALE = 2.2f;

    private static final String[] OVERSEAS_ANIME_KEYWORDS = {
            "日本", "东京", "京都", "大阪", "镰仓", "神奈川", "北海道", "秋叶原", "江之岛", "新宿", "涩谷"
    };

    private static final String[] DOMESTIC_LOCATION_KEYWORDS = {
            "中国", "浙江", "杭州", "西湖", "北京", "上海", "苏州", "成都", "西安",
            "南京", "广州", "深圳", "重庆", "武汉", "厦门", "青岛", "大理", "丽江",
            "桂林", "黄山", "故宫", "长城", "西藏", "拉萨", "新疆", "三亚", "长沙",
            "天津", "哈尔滨", "张家界", "九寨沟", "敦煌", "泰山", "峨眉山", "乌镇",
            "鼓浪屿", "外滩", "颐和园", "天坛", "兵马俑", "洪崖洞", "省", "市"
    };

    private static final String[] DOMESTIC_DESC_KEYWORDS = {
            "国内", "景点", "导览", "景区", "古镇", "博物院", "博物馆"
    };

    private static final String[] ANIME_DESC_KEYWORDS = {
            "动漫", "动画", "番剧", "圣地", "巡礼", "分镜", "剧集", "原作", "二次元", "角色", "anime"
    };

    private PilgrimPassportHelper() {
    }

    public static final class WorkStamp {
        @NonNull public final String workName;
        public final int count;
        public final float progressRatio;

        public WorkStamp(@NonNull String workName, int count, float progressRatio) {
            this.workName = workName;
            this.count = Math.max(0, count);
            this.progressRatio = clampUnitRatio(progressRatio);
        }
    }

    public static final class PassportStats {
        public final int totalCheckIns;
        public final int uniqueWorksCount;
        public final int uniqueLocationsCount;
        public final int animeCount;
        public final int domesticCount;
        public final long latestTimestamp;
        @NonNull public final String latestDateLabel;
        @NonNull public final String latestTitle;
        @NonNull public final List<WorkStamp> topWorks;

        public PassportStats(
                int totalCheckIns,
                int uniqueWorksCount,
                int uniqueLocationsCount,
                int animeCount,
                int domesticCount,
                long latestTimestamp,
                @NonNull String latestDateLabel,
                @NonNull String latestTitle,
                @NonNull List<WorkStamp> topWorks
        ) {
            this.totalCheckIns = Math.max(0, totalCheckIns);
            this.uniqueWorksCount = Math.max(0, uniqueWorksCount);
            this.uniqueLocationsCount = Math.max(0, uniqueLocationsCount);
            this.animeCount = Math.max(0, animeCount);
            this.domesticCount = Math.max(0, domesticCount);
            this.latestTimestamp = Math.max(0L, latestTimestamp);
            this.latestDateLabel = latestDateLabel;
            this.latestTitle = latestTitle;
            this.topWorks = Collections.unmodifiableList(new ArrayList<>(topWorks));
        }

        public boolean isEmpty() {
            return totalCheckIns <= 0;
        }
    }

    @NonNull
    public static PassportStats computeStats(@Nullable List<PilgrimRecord> records) {
        return computeStats(records, DEFAULT_MAX_TOP_WORKS);
    }

    @NonNull
    public static PassportStats computeStats(@Nullable List<PilgrimRecord> records, int maxTopWorks) {
        if (records == null || records.isEmpty()) {
            return new PassportStats(0, 0, 0, 0, 0, 0L, "", "", Collections.emptyList());
        }

        int totalCheckIns = 0;
        int animeCount = 0;
        int domesticCount = 0;
        long latestTimestamp = 0L;
        PilgrimRecord latestRecord = null;
        PilgrimRecord firstValidRecord = null;

        Map<String, WorkBucket> workBuckets = new HashMap<>();
        Set<String> locationKeys = new HashSet<>();

        for (PilgrimRecord record : records) {
            if (record == null) {
                continue;
            }
            totalCheckIns++;
            if (firstValidRecord == null) {
                firstValidRecord = record;
            }

            if (isDomesticRecord(record)) {
                domesticCount++;
            } else {
                animeCount++;
            }

            if (record.timestamp > 0L && (latestRecord == null || record.timestamp > latestTimestamp)) {
                latestTimestamp = record.timestamp;
                latestRecord = record;
            }

            String workName = safeTrim(record.animeName);
            if (!workName.isEmpty()) {
                String workKey = workName.toLowerCase(Locale.ROOT);
                WorkBucket bucket = workBuckets.get(workKey);
                if (bucket == null) {
                    bucket = new WorkBucket(workName, record.timestamp);
                    workBuckets.put(workKey, bucket);
                } else {
                    bucket.count++;
                    if (record.timestamp > bucket.latestTimestamp) {
                        bucket.latestTimestamp = record.timestamp;
                        bucket.displayName = workName;
                    }
                }
            }

            String locationName = safeTrim(record.locationName);
            if (!locationName.isEmpty()) {
                locationKeys.add(locationName.toLowerCase(Locale.ROOT));
            }
        }

        if (totalCheckIns == 0) {
            return new PassportStats(0, 0, 0, 0, 0, 0L, "", "", Collections.emptyList());
        }

        PilgrimRecord chosenLatest = latestRecord != null ? latestRecord : firstValidRecord;
        String latestTitle = chosenLatest == null
                ? ""
                : chooseFirstNonBlank(chosenLatest.animeName, chosenLatest.locationName, "");
        String latestDateLabel = latestTimestamp > 0L ? formatShortDate(latestTimestamp) : "";

        List<WorkBucket> sortedBuckets = new ArrayList<>(workBuckets.values());
        Collections.sort(sortedBuckets, (left, right) -> {
            int countCompare = Integer.compare(right.count, left.count);
            if (countCompare != 0) {
                return countCompare;
            }
            int timeCompare = Long.compare(right.latestTimestamp, left.latestTimestamp);
            if (timeCompare != 0) {
                return timeCompare;
            }
            return left.displayName.compareToIgnoreCase(right.displayName);
        });

        int limit = maxTopWorks <= 0 ? 0 : Math.min(maxTopWorks, sortedBuckets.size());
        List<WorkStamp> topWorks = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            WorkBucket bucket = sortedBuckets.get(i);
            float ratio = (float) bucket.count / (float) totalCheckIns;
            topWorks.add(new WorkStamp(bucket.displayName, bucket.count, ratio));
        }

        return new PassportStats(
                totalCheckIns,
                workBuckets.size(),
                locationKeys.size(),
                animeCount,
                domesticCount,
                latestTimestamp,
                latestDateLabel,
                latestTitle,
                topWorks
        );
    }

    public static boolean isDomesticRecord(@Nullable PilgrimRecord record) {
        if (record == null) {
            return false;
        }
        if (!isBlank(record.referenceImageUrl)) {
            return false;
        }
        String titleAndLocation = (chooseFirstNonBlank(record.animeName, "") + " "
                + chooseFirstNonBlank(record.locationName, "")).trim();
        String description = chooseFirstNonBlank(record.description, "");

        if (containsAnyKeyword(titleAndLocation, OVERSEAS_ANIME_KEYWORDS)) {
            return false;
        }
        if (containsAnyKeyword(titleAndLocation, DOMESTIC_LOCATION_KEYWORDS)) {
            return true;
        }
        String combinedLower = (titleAndLocation + " " + description).toLowerCase(Locale.ROOT);
        return !containsAnyKeyword(combinedLower, ANIME_DESC_KEYWORDS)
                && containsAnyKeyword(description, DOMESTIC_DESC_KEYWORDS);
    }

    public static float clampLightboxScale(float rawScale) {
        if (Float.isNaN(rawScale) || Float.isInfinite(rawScale)) {
            return LIGHTBOX_MIN_SCALE;
        }
        return Math.max(LIGHTBOX_MIN_SCALE, Math.min(LIGHTBOX_MAX_SCALE, rawScale));
    }

    @NonNull
    public static String formatShortDate(long timestamp) {
        if (timestamp <= 0L) {
            return "";
        }
        return new SimpleDateFormat("yyyy.MM.dd", Locale.US).format(new Date(timestamp));
    }

    /**
     * Launches a dark fullscreen pinch-zoom / double-tap / pan lightbox for a diary record photo.
     */
    @Nullable
    public static Dialog showPhotoLightbox(
            @NonNull AppCompatActivity activity,
            @Nullable PilgrimRecord record
    ) {
        if (record == null || activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        boolean hasLocal = !isBlank(record.localImageUri);
        boolean hasRef = !isBlank(record.referenceImageUrl);
        if (!hasLocal && !hasRef) {
            return null;
        }

        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        View root = LayoutInflater.from(activity).inflate(R.layout.dialog_photo_lightbox, null, false);
        dialog.setContentView(root);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.parseColor("#F5080C18")));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowCompat.setDecorFitsSystemWindows(window, false);
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, root);
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }

        ImageView ivPhoto = root.findViewById(R.id.ivLightboxPhoto);
        ProgressBar pbLoading = root.findViewById(R.id.pbLightboxLoading);
        View topBar = root.findViewById(R.id.layoutLightboxTopBar);
        View bottomBar = root.findViewById(R.id.layoutLightboxBottomBar);
        TextView tvZoomBadge = root.findViewById(R.id.tvLightboxZoomBadge);
        TextView btnClose = root.findViewById(R.id.btnLightboxClose);
        TextView tvTitle = root.findViewById(R.id.tvLightboxTitle);
        TextView tvLocation = root.findViewById(R.id.tvLightboxLocation);

        GradientDrawable bottomScrim = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] {Color.parseColor("#E6070B16"), Color.parseColor("#88070B16"), Color.TRANSPARENT}
        );
        bottomBar.setBackground(bottomScrim);

        String titleText = chooseFirstNonBlank(record.animeName, record.locationName, "巡礼实拍原图");
        String locationText = chooseFirstNonBlank(record.locationName, "现实巡礼坐标");
        String dateText = formatShortDate(record.timestamp);
        tvTitle.setText(titleText);
        tvLocation.setText(dateText.isEmpty() ? locationText : (locationText + " · " + dateText));

        final int topPadStart = topBar.getPaddingStart();
        final int topPadTop = topBar.getPaddingTop();
        final int topPadEnd = topBar.getPaddingEnd();
        final int topPadBottom = topBar.getPaddingBottom();

        final int bottomPadStart = bottomBar.getPaddingStart();
        final int bottomPadTop = bottomBar.getPaddingTop();
        final int bottomPadEnd = bottomBar.getPaddingEnd();
        final int bottomPadBottom = bottomBar.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            topBar.setPaddingRelative(
                    topPadStart + bars.left,
                    topPadTop + bars.top,
                    topPadEnd + bars.right,
                    topPadBottom
            );
            bottomBar.setPaddingRelative(
                    bottomPadStart + bars.left,
                    bottomPadTop,
                    bottomPadEnd + bars.right,
                    bottomPadBottom + bars.bottom
            );
            return insets;
        });

        LightboxZoomController zoomController = new LightboxZoomController(ivPhoto, tvZoomBadge);
        ivPhoto.setOnTouchListener(zoomController);
        ivPhoto.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                zoomController.resetToFitCenter();
            }
        });

        UiMotionHelper.attachSpringPress(btnClose);
        btnClose.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });

        pbLoading.setVisibility(View.VISIBLE);
        CustomTarget<Drawable> target = new CustomTarget<Drawable>() {
            @Override
            public void onResourceReady(@NonNull Drawable resource, @Nullable Transition<? super Drawable> transition) {
                pbLoading.setVisibility(View.GONE);
                ivPhoto.setImageDrawable(resource);
                zoomController.resetToFitCenter();
            }

            @Override
            public void onLoadCleared(@Nullable Drawable placeholder) {
                ivPhoto.setImageDrawable(placeholder);
            }

            @Override
            public void onLoadFailed(@Nullable Drawable errorDrawable) {
                pbLoading.setVisibility(View.GONE);
                if (!activity.isFinishing() && !activity.isDestroyed() && dialog.isShowing()) {
                    Toast.makeText(activity, "原图加载失败，请稍后重试", Toast.LENGTH_SHORT).show();
                }
            }
        };

        RequestBuilder<Drawable> request;
        if (hasLocal) {
            request = Glide.with(activity).load(Uri.parse(record.localImageUri));
            if (hasRef) {
                request = request.error(Glide.with(activity).load(record.referenceImageUrl));
            }
        } else {
            request = Glide.with(activity).load(record.referenceImageUrl);
        }
        request.into(target);

        dialog.setOnDismissListener(d -> {
            zoomController.cancelAnimations();
            if (!activity.isDestroyed()) {
                Glide.with(activity).clear(target);
            }
        });

        dialog.show();
        ViewCompat.requestApplyInsets(root);
        return dialog;
    }

    private static float clampUnitRatio(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }

    private static boolean containsAnyKeyword(@Nullable String text, @Nullable String[] keywords) {
        if (isBlank(text) || keywords == null) {
            return false;
        }
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    private static String chooseFirstNonBlank(@Nullable String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (!isBlank(value)) {
                return value.trim();
            }
        }
        return "";
    }

    @NonNull
    private static String safeTrim(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    private static final class WorkBucket {
        String displayName;
        int count = 1;
        long latestTimestamp;

        WorkBucket(@NonNull String displayName, long latestTimestamp) {
            this.displayName = displayName;
            this.latestTimestamp = latestTimestamp;
        }
    }

    private static final class LightboxZoomController implements View.OnTouchListener {
        private static final int INVALID_POINTER_ID = -1;

        private final ImageView imageView;
        @Nullable private final TextView zoomBadge;
        private final Matrix drawMatrix = new Matrix();
        private final RectF mappedRect = new RectF();
        private final ScaleGestureDetector scaleDetector;
        private final GestureDetector gestureDetector;

        private float baseScale = 1.0f;
        private float currentRelativeScale = LIGHTBOX_MIN_SCALE;
        private int activePointerId = INVALID_POINTER_ID;
        private float lastTouchX;
        private float lastTouchY;
        @Nullable private ValueAnimator zoomAnimator;

        LightboxZoomController(@NonNull ImageView imageView, @Nullable TextView zoomBadge) {
            this.imageView = imageView;
            this.zoomBadge = zoomBadge;
            this.scaleDetector = new ScaleGestureDetector(
                    imageView.getContext(),
                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        @Override
                        public boolean onScale(@NonNull ScaleGestureDetector detector) {
                            cancelAnimations();
                            float targetScale = clampLightboxScale(currentRelativeScale * detector.getScaleFactor());
                            applyZoomAt(targetScale, detector.getFocusX(), detector.getFocusY());
                            return true;
                        }
                    }
            );
            this.gestureDetector = new GestureDetector(
                    imageView.getContext(),
                    new GestureDetector.SimpleOnGestureListener() {
                        @Override
                        public boolean onDoubleTap(@NonNull MotionEvent e) {
                            float target = currentRelativeScale > 1.25f
                                    ? LIGHTBOX_MIN_SCALE
                                    : LIGHTBOX_DOUBLE_TAP_SCALE;
                            animateZoomTo(target, e.getX(), e.getY());
                            return true;
                        }
                    }
            );
        }

        void resetToFitCenter() {
            Drawable drawable = imageView.getDrawable();
            int vw = imageView.getWidth();
            int vh = imageView.getHeight();
            if (drawable == null || vw <= 0 || vh <= 0) {
                return;
            }
            int dw = drawable.getIntrinsicWidth();
            int dh = drawable.getIntrinsicHeight();
            if (dw <= 0 || dh <= 0) {
                return;
            }
            cancelAnimations();
            float scaleX = vw / (float) dw;
            float scaleY = vh / (float) dh;
            baseScale = Math.min(scaleX, scaleY);
            currentRelativeScale = LIGHTBOX_MIN_SCALE;

            drawMatrix.reset();
            drawMatrix.postScale(baseScale, baseScale);
            float dx = (vw - dw * baseScale) * 0.5f;
            float dy = (vh - dh * baseScale) * 0.5f;
            drawMatrix.postTranslate(dx, dy);
            imageView.setImageMatrix(drawMatrix);
            updateZoomLabel();
        }

        void cancelAnimations() {
            if (zoomAnimator != null) {
                zoomAnimator.cancel();
                zoomAnimator = null;
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouch(View v, MotionEvent event) {
            scaleDetector.onTouchEvent(event);
            gestureDetector.onTouchEvent(event);

            int action = event.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    activePointerId = event.getPointerId(0);
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!scaleDetector.isInProgress() && currentRelativeScale > 1.01f) {
                        int pointerIndex = event.findPointerIndex(activePointerId);
                        if (pointerIndex >= 0) {
                            float x = event.getX(pointerIndex);
                            float y = event.getY(pointerIndex);
                            float dx = x - lastTouchX;
                            float dy = y - lastTouchY;
                            drawMatrix.postTranslate(dx, dy);
                            clampTranslation();
                            imageView.setImageMatrix(drawMatrix);
                            lastTouchX = x;
                            lastTouchY = y;
                        }
                    }
                    break;
                case MotionEvent.ACTION_POINTER_UP:
                    int upIndex = event.getActionIndex();
                    int pointerId = event.getPointerId(upIndex);
                    if (pointerId == activePointerId) {
                        int newIndex = upIndex == 0 ? 1 : 0;
                        if (newIndex < event.getPointerCount()) {
                            activePointerId = event.getPointerId(newIndex);
                            lastTouchX = event.getX(newIndex);
                            lastTouchY = event.getY(newIndex);
                        } else {
                            activePointerId = INVALID_POINTER_ID;
                        }
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    activePointerId = INVALID_POINTER_ID;
                    break;
                default:
                    break;
            }
            return true;
        }

        private void animateZoomTo(float targetScale, float focusX, float focusY) {
            cancelAnimations();
            final float startScale = currentRelativeScale;
            final float clampedTarget = clampLightboxScale(targetScale);
            zoomAnimator = ValueAnimator.ofFloat(startScale, clampedTarget);
            zoomAnimator.setDuration(220L);
            zoomAnimator.setInterpolator(new DecelerateInterpolator());
            zoomAnimator.addUpdateListener(anim -> {
                float value = (float) anim.getAnimatedValue();
                applyZoomAt(value, focusX, focusY);
            });
            zoomAnimator.start();
        }

        private void applyZoomAt(float targetRelativeScale, float focusX, float focusY) {
            float clamped = clampLightboxScale(targetRelativeScale);
            if (currentRelativeScale <= 0f) {
                currentRelativeScale = LIGHTBOX_MIN_SCALE;
            }
            float factor = clamped / currentRelativeScale;
            drawMatrix.postScale(factor, factor, focusX, focusY);
            currentRelativeScale = clamped;
            clampTranslation();
            imageView.setImageMatrix(drawMatrix);
            updateZoomLabel();
        }

        private void clampTranslation() {
            Drawable drawable = imageView.getDrawable();
            int vw = imageView.getWidth();
            int vh = imageView.getHeight();
            if (drawable == null || vw <= 0 || vh <= 0) {
                return;
            }
            int dw = drawable.getIntrinsicWidth();
            int dh = drawable.getIntrinsicHeight();
            if (dw <= 0 || dh <= 0) {
                return;
            }
            mappedRect.set(0f, 0f, dw, dh);
            drawMatrix.mapRect(mappedRect);

            float dx = 0f;
            float dy = 0f;
            if (mappedRect.width() <= vw) {
                dx = (vw - mappedRect.width()) * 0.5f - mappedRect.left;
            } else if (mappedRect.left > 0f) {
                dx = -mappedRect.left;
            } else if (mappedRect.right < vw) {
                dx = vw - mappedRect.right;
            }

            if (mappedRect.height() <= vh) {
                dy = (vh - mappedRect.height()) * 0.5f - mappedRect.top;
            } else if (mappedRect.top > 0f) {
                dy = -mappedRect.top;
            } else if (mappedRect.bottom < vh) {
                dy = vh - mappedRect.bottom;
            }

            if (dx != 0f || dy != 0f) {
                drawMatrix.postTranslate(dx, dy);
            }
        }

        private void updateZoomLabel() {
            if (zoomBadge == null) {
                return;
            }
            if (currentRelativeScale <= 1.03f) {
                zoomBadge.setText("1.0× · 双指或双击缩放");
            } else {
                zoomBadge.setText(String.format(Locale.US, "%.1f× · 拖动查看细节", currentRelativeScale));
            }
        }
    }
}
