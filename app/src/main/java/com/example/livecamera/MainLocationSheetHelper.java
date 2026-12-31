package com.example.livecamera;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.List;
import java.util.function.Consumer;

/**
 * Destination candidate confirmation bottom sheet builder, OSM attribution/row formatting,
 * and external map navigation intent launcher extracted from {@link MainActivity}.
 */
final class MainLocationSheetHelper {

    private static final String DEBUG_TAG = "TOUR_DEBUG";

    interface CandidateSelectionCallbacks {
        boolean isStaleSearch();

        /**
         * Invoked synchronously before the bottom sheet is dismissed when a user chooses a candidate.
         */
        void onCandidateSelected(@NonNull LocationSearchClient.LocationResult chosen);

        void onUseNameSearch(@NonNull String displayName);
    }

    private MainLocationSheetHelper() {
    }

    static void showLocationCandidateBottomSheet(
            @NonNull AppCompatActivity activity,
            boolean isDomestic,
            @NonNull LocationSearchClient.LocationResult locationResult,
            @NonNull String displayName,
            @NonNull List<LocationSearchClient.LocationResult> choices,
            @NonNull CandidateSelectionCallbacks callbacks
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        BottomSheetDialog sheetDialog = new BottomSheetDialog(activity);
        View sheetView = activity.getLayoutInflater().inflate(
                R.layout.dialog_location_candidate_sheet,
                null,
                false
        );
        AppThemeStyler.applyToBottomSheet(activity, sheetView);

        View handleView = sheetView.findViewById(R.id.viewLocationSheetHandle);
        if (handleView != null) {
            handleView.setBackgroundTintList(ColorStateList.valueOf(palette.stroke));
        }

        TextView tvBadge = sheetView.findViewById(R.id.tvLocationSheetBadge);
        if (tvBadge != null) {
            tvBadge.setBackgroundResource(isDomestic
                    ? R.drawable.bg_diary_badge_domestic
                    : R.drawable.bg_overseas_badge);
        }

        TextView tvTitle = sheetView.findViewById(R.id.tvLocationSheetTitle);
        if (tvTitle != null) {
            tvTitle.setTextColor(palette.textPrimary);
        }

        TextView tvSubtitle = sheetView.findViewById(R.id.tvLocationSheetSubtitle);
        if (tvSubtitle != null) {
            tvSubtitle.setText("已识别为「" + displayName + "」，请核对下方候选坐标；若均不符可直接按名称搜索。");
            tvSubtitle.setTextColor(palette.textSecondary);
        }

        TextView tvAttribution = sheetView.findViewById(R.id.tvLocationSheetAttribution);
        if (tvAttribution != null) {
            String attributionText = formatAttributionText(locationResult.getAttribution());
            if (isBlank(attributionText)) {
                tvAttribution.setVisibility(View.GONE);
            } else {
                tvAttribution.setVisibility(View.VISIBLE);
                tvAttribution.setText(attributionText);
                if ("Google Maps".equals(attributionText)) {
                    tvAttribution.setTextSize(12);
                    tvAttribution.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
                    tvAttribution.setSingleLine(true);
                }
                tvAttribution.setTextColor(palette.textSecondary);
                GradientDrawable attributionBg = new GradientDrawable();
                attributionBg.setShape(GradientDrawable.RECTANGLE);
                attributionBg.setCornerRadius(dp(activity, 12));
                attributionBg.setColor(palette.surfaceElevated);
                attributionBg.setStroke(
                        Math.max(1, dp(activity, 1)),
                        withAlpha(palette.stroke, palette.isDark ? 190 : 215)
                );
                tvAttribution.setBackground(attributionBg);
            }
        }

        LinearLayout layoutCandidates = sheetView.findViewById(R.id.layoutLocationCandidates);
        if (layoutCandidates != null) {
            int oneDp = Math.max(1, dp(activity, 1));
            for (int i = 0; i < choices.size(); i++) {
                final LocationSearchClient.LocationResult chosen = choices.get(i);
                View rowView = createCandidateRowView(
                        activity,
                        layoutCandidates,
                        palette,
                        oneDp,
                        chosen,
                        i == choices.size() - 1,
                        view -> {
                            UiMotionHelper.confirm(view);
                            if (!callbacks.isStaleSearch()) {
                                callbacks.onCandidateSelected(chosen);
                            }
                            sheetDialog.dismiss();
                        }
                );
                layoutCandidates.addView(rowView);
            }
        }

        MaterialButton btnUseNameSearch = sheetView.findViewById(R.id.btnLocationUseNameSearch);
        if (btnUseNameSearch != null) {
            btnUseNameSearch.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnUseNameSearch.setTextColor(palette.primary);
            btnUseNameSearch.setIconTint(ColorStateList.valueOf(palette.primary));
            btnUseNameSearch.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
            UiMotionHelper.attachSpringPress(btnUseNameSearch);
            btnUseNameSearch.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                sheetDialog.dismiss();
                if (callbacks.isStaleSearch()) {
                    return;
                }
                callbacks.onUseNameSearch(displayName);
            });
        }

        MaterialButton btnCancel = sheetView.findViewById(R.id.btnLocationSheetCancel);
        if (sheetView instanceof LinearLayout) {
            LinearLayout sheetRoot = (LinearLayout) sheetView;
            MaterialButton btnTaxiCard = new MaterialButton(activity);
            btnTaxiCard.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            btnTaxiCard.setText("出示问路大字卡");
            btnTaxiCard.setAllCaps(false);
            btnTaxiCard.setTextSize(14f);
            btnTaxiCard.setTypeface(null, Typeface.BOLD);
            btnTaxiCard.setInsetTop(0);
            btnTaxiCard.setInsetBottom(0);
            btnTaxiCard.setMinHeight(dp(activity, 46));
            btnTaxiCard.setCornerRadius(dp(activity, 16));
            btnTaxiCard.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
            btnTaxiCard.setTextColor(palette.textPrimary);
            btnTaxiCard.setIconResource(R.drawable.ic_compass_domestic);
            btnTaxiCard.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            btnTaxiCard.setIconPadding(dp(activity, 7));
            btnTaxiCard.setIconSize(dp(activity, 17));
            btnTaxiCard.setIconTint(ColorStateList.valueOf(palette.primary));
            btnTaxiCard.setStrokeWidth(Math.max(1, dp(activity, 1)));
            btnTaxiCard.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            btnTaxiCard.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
            UiMotionHelper.attachSpringPress(btnTaxiCard);

            LocationSearchClient.LocationResult primaryCandidate =
                    (!choices.isEmpty() && choices.get(0) != null) ? choices.get(0) : locationResult;
            String taxiPlaceName = chooseFirstNonBlank(
                    displayName,
                    primaryCandidate.getName(),
                    locationResult.getName(),
                    "目的地"
            );
            String taxiAddress = chooseFirstNonBlank(
                    primaryCandidate.getAddress(),
                    locationResult.getAddress()
            );
            String taxiSubtitle = isDomestic ? "国内地标" : "动漫圣地巡礼";
            Double taxiLat = primaryCandidate.hasCoordinates()
                    ? primaryCandidate.getLatitude()
                    : (locationResult.hasCoordinates() ? locationResult.getLatitude() : null);
            Double taxiLng = primaryCandidate.hasCoordinates()
                    ? primaryCandidate.getLongitude()
                    : (locationResult.hasCoordinates() ? locationResult.getLongitude() : null);

            btnTaxiCard.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                PilgrimTaxiCardHelper.TaxiCardPayload payload = PilgrimTaxiCardHelper.buildPayload(
                        taxiPlaceName,
                        taxiAddress,
                        taxiSubtitle,
                        taxiLat,
                        taxiLng
                );
                PilgrimTaxiCardHelper.show(activity, payload);
            });

            LinearLayout.LayoutParams taxiLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            taxiLp.topMargin = dp(activity, 8);
            int cancelIndex = btnCancel != null ? sheetRoot.indexOfChild(btnCancel) : -1;
            if (cancelIndex >= 0) {
                sheetRoot.addView(btnTaxiCard, cancelIndex, taxiLp);
            } else {
                sheetRoot.addView(btnTaxiCard, taxiLp);
            }
        }

        if (btnCancel != null) {
            btnCancel.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            btnCancel.setTextColor(palette.textSecondary);
            btnCancel.setStrokeWidth(Math.max(1, dp(activity, 1)));
            btnCancel.setStrokeColor(ColorStateList.valueOf(
                    withAlpha(palette.stroke, palette.isDark ? 185 : 210)
            ));
            btnCancel.setRippleColor(ColorStateList.valueOf(withAlpha(palette.textSecondary, 28)));
            UiMotionHelper.attachSpringPress(btnCancel);
            btnCancel.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                sheetDialog.dismiss();
            });
        }

        AppThemeStyler.presentBottomSheet(sheetDialog, sheetView);
    }

    @NonNull
    private static View createCandidateRowView(
            @NonNull AppCompatActivity activity,
            @NonNull ViewGroup parent,
            @NonNull AppThemeStyler.Palette palette,
            int strokeWidthPx,
            @NonNull LocationSearchClient.LocationResult chosen,
            boolean isLastRow,
            @NonNull View.OnClickListener onClickListener
    ) {
        View rowView = activity.getLayoutInflater().inflate(
                R.layout.item_location_candidate_row,
                parent,
                false
        );
        MaterialCardView card = rowView.findViewById(R.id.cardLocationCandidate);
        View pinBadge = rowView.findViewById(R.id.layoutCandidatePinBadge);
        ImageView ivPin = rowView.findViewById(R.id.ivCandidatePin);
        TextView tvName = rowView.findViewById(R.id.tvCandidateName);
        TextView tvAddress = rowView.findViewById(R.id.tvCandidateAddress);
        ImageView ivChevron = rowView.findViewById(R.id.ivCandidateChevron);

        if (card != null) {
            if (isLastRow && card.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) card.getLayoutParams()).bottomMargin = 0;
            }
            card.setCardBackgroundColor(palette.surfaceElevated);
            card.setStrokeColor(palette.stroke);
            card.setStrokeWidth(strokeWidthPx);
            card.setCardElevation(0f);
            card.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
            UiMotionHelper.attachSpringPress(card);
            card.setOnClickListener(onClickListener);
        }

        if (pinBadge != null) {
            GradientDrawable pinBg = new GradientDrawable();
            pinBg.setShape(GradientDrawable.OVAL);
            pinBg.setColor(palette.softPrimaryBg);
            pinBadge.setBackground(pinBg);
        }
        if (ivPin != null) {
            ivPin.setImageTintList(ColorStateList.valueOf(palette.primary));
        }
        if (tvName != null) {
            tvName.setText(chosen.getPlaceKind().isEmpty() ? chosen.getName() : chosen.getName()+" · "+chosen.getPlaceKind());
            tvName.setTextColor(palette.textPrimary);
        }
        if (tvAddress != null) {
            String address = formatCandidateAddress(chosen.getAddress());
            if (isBlank(address)) {
                tvAddress.setVisibility(View.GONE);
            } else {
                tvAddress.setVisibility(View.VISIBLE);
                tvAddress.setText(address);
                tvAddress.setTextColor(palette.textSecondary);
            }
        }
        if (ivChevron != null) {
            ivChevron.setImageTintList(ColorStateList.valueOf(palette.textSecondary));
        }
        return rowView;
    }

    @NonNull
    static String formatAttributionText(@Nullable String rawAttribution) {
        String trimmed = rawAttribution == null ? "" : rawAttribution.trim();
        return trimmed.isEmpty() || "Google Maps".equals(trimmed) ? trimmed : "数据来源：" + trimmed;
    }

    @NonNull
    static String formatCandidateAddress(@Nullable String rawAddress) {
        return rawAddress == null ? "" : rawAddress.trim();
    }

    static void openMapNavigation(
            @NonNull Context context,
            @Nullable String locationName,
            boolean isDomestic,
            @Nullable String targetDisplayName,
            @Nullable String targetAddress,
            @Nullable Double targetLatitude,
            @Nullable Double targetLongitude,
            @Nullable Double deviceLatitude,
            @Nullable Double deviceLongitude,
            @NonNull Consumer<String> toastCallback
    ) {
        if (locationName == null || locationName.trim().isEmpty()) {
            return;
        }
        try {
            if (targetLatitude != null && targetLongitude != null) {
                openPreciseMap(
                        context,
                        locationName,
                        isDomestic,
                        targetDisplayName,
                        targetAddress,
                        targetLatitude,
                        targetLongitude,
                        deviceLatitude,
                        deviceLongitude
                );
                return;
            }
            launchMapSearch(context, locationName);
        } catch (Exception e) {
            Log.e(DEBUG_TAG, "打开地图失败: " + locationName, e);
            toastCallback.accept("打开地图失败，请稍后重试");
        }
    }

    private static void openPreciseMap(
            @NonNull Context context,
            @NonNull String fallbackLocationName,
            boolean isDomestic,
            @Nullable String targetDisplayName,
            @Nullable String targetAddress,
            double latitude,
            double longitude,
            @Nullable Double deviceLatitude,
            @Nullable Double deviceLongitude
    ) {
        // A generic geo: intent doesn't state WGS84/GCJ-02. For domestic points
        // delegate by verified name/address until a vendor conversion is ready.
        if (isDomestic) {
            String queryText = chooseFirstNonBlank(targetAddress, targetDisplayName, fallbackLocationName);
            launchMapSearch(context, queryText);
            return;
        }
        Uri directionsUri = buildGoogleMapsDirectionsUri(latitude, longitude, deviceLatitude, deviceLongitude);
        Intent webIntent = new Intent(Intent.ACTION_VIEW, directionsUri);
        context.startActivity(webIntent);
    }

    private static void launchMapSearch(@NonNull Context context, @NonNull String queryText) {
        Intent mapIntent = new Intent(Intent.ACTION_VIEW, buildGeoSearchUri(queryText));
        if (mapIntent.resolveActivity(context.getPackageManager()) != null) {
            context.startActivity(mapIntent);
            return;
        }
        Intent webIntent = new Intent(Intent.ACTION_VIEW, buildGoogleMapsSearchUri(queryText));
        context.startActivity(webIntent);
    }

    @NonNull
    static Uri buildGeoSearchUri(@NonNull String queryText) {
        return Uri.parse("geo:0,0?q=" + Uri.encode(queryText));
    }

    @NonNull
    static Uri buildGoogleMapsSearchUri(@NonNull String queryText) {
        return Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(queryText));
    }

    @NonNull
    static Uri buildGoogleMapsDirectionsUri(
            double destinationLatitude,
            double destinationLongitude,
            @Nullable Double originLatitude,
            @Nullable Double originLongitude
    ) {
        StringBuilder directionsUrl = new StringBuilder("https://www.google.com/maps/dir/?api=1");
        if (originLatitude != null && originLongitude != null) {
            directionsUrl.append("&origin=")
                    .append(originLatitude)
                    .append(",")
                    .append(originLongitude);
        }
        directionsUrl.append("&destination=")
                .append(destinationLatitude)
                .append(",")
                .append(destinationLongitude)
                .append("&travelmode=driving");
        return Uri.parse(directionsUrl.toString());
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(
                Math.max(0, Math.min(255, alpha)),
                Color.red(color),
                Color.green(color),
                Color.blue(color)
        );
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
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
}
