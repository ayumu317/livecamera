package com.example.livecamera;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Package-private UI binder for horizontal spot check-in carousels, diary check-in badges,
 * distance/episode tags, external navigation, contextual follow-up strips, and welcome
 * suggestion cards.
 */
final class AgentSpotCarouselBinder {

    interface Callbacks {
        boolean isDestroyed();

        @Nullable
        AppAgentBridge.LiveAppTelemetry getLiveTelemetry();

        void onSubmitPrompt(@NonNull String prompt, @NonNull String explicitIntent);
    }

    private final AppCompatActivity activity;
    private final View rootView;
    @Nullable private final View cardWelcome;
    @Nullable private final LinearLayout layoutDynamicSuggestions;
    private final Callbacks callbacks;

    @Nullable private View activeFollowUpStrip;

    AgentSpotCarouselBinder(
            @NonNull AppCompatActivity activity,
            @NonNull View rootView,
            @Nullable View cardWelcome,
            @Nullable LinearLayout layoutDynamicSuggestions,
            @NonNull Callbacks callbacks
    ) {
        this.activity = activity;
        this.rootView = rootView;
        this.cardWelcome = cardWelcome;
        this.layoutDynamicSuggestions = layoutDynamicSuggestions;
        this.callbacks = callbacks;
    }

    void bindWelcomeQuickChips() {
        View chipNearby = rootView.findViewById(R.id.chipQuickNearby);
        View chipPlan = rootView.findViewById(R.id.chipQuickPlan);
        View chipDiary = rootView.findViewById(R.id.chipQuickDiary);
        View chipPhoto = rootView.findViewById(R.id.chipQuickPhotoTips);

        if (chipNearby != null) {
            UiMotionHelper.attachSpringPress(chipNearby);
            chipNearby.setOnClickListener(v -> callbacks.onSubmitPrompt("帮我查一下附近步行可达的同作品取景机位", "nearby_spots"));
        }
        if (chipPlan != null) {
            UiMotionHelper.attachSpringPress(chipPlan);
            chipPlan.setOnClickListener(v -> callbacks.onSubmitPrompt("帮我按顺路顺序整理一份半日巡礼路线草案", "plan_route"));
        }
        if (chipDiary != null) {
            UiMotionHelper.attachSpringPress(chipDiary);
            chipDiary.setOnClickListener(v -> callbacks.onSubmitPrompt("帮我总结目前的巡礼手帐足迹并给出补拍建议", "summarize_diary"));
        }
        if (chipPhoto != null) {
            UiMotionHelper.attachSpringPress(chipPhoto);
            chipPhoto.setOnClickListener(v -> callbacks.onSubmitPrompt("这个机位什么时间段光线最好、怎么构图更还原？", "ask_scene"));
        }
    }

    void animateWelcomeEntry() {
        if (cardWelcome == null || cardWelcome.getVisibility() != View.VISIBLE) {
            return;
        }
        UiMotionHelper.springPopIn(cardWelcome, 0L);
        UiMotionHelper.staggerSpringPopIn(
                55L,
                rootView.findViewById(R.id.chipQuickNearby),
                rootView.findViewById(R.id.chipQuickPlan),
                rootView.findViewById(R.id.chipQuickDiary),
                rootView.findViewById(R.id.chipQuickPhotoTips)
        );
    }

    void applyWelcomeDeskTheme(@NonNull AppThemeStyler.Palette palette) {
        if (cardWelcome == null) {
            return;
        }
        TextView tvTitle = cardWelcome.findViewById(R.id.tvAgentWelcomeTitle);
        if (tvTitle != null) {
            tvTitle.setTextColor(palette.textPrimary);
        }
        TextView tvSub = cardWelcome.findViewById(R.id.tvAgentWelcomeSub);
        if (tvSub != null) {
            tvSub.setTextColor(palette.textSecondary);
        }
        int[] quickCardIds = {
                R.id.chipQuickNearby,
                R.id.chipQuickPlan,
                R.id.chipQuickDiary,
                R.id.chipQuickPhotoTips
        };
        for (int id : quickCardIds) {
            View card = cardWelcome.findViewById(id);
            if (!(card instanceof ViewGroup)) {
                continue;
            }
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(dp(16));
            bg.setColor(palette.isDark ? palette.surface : palette.surfaceElevated);
            bg.setStroke(Math.max(1, dp(1)), palette.stroke);
            card.setBackground(bg);

            ViewGroup group = (ViewGroup) card;
            if (group.getChildCount() > 0 && group.getChildAt(0) instanceof TextView) {
                ((TextView) group.getChildAt(0)).setTextColor(palette.primary);
            }
            if (group.getChildCount() > 1 && group.getChildAt(1) instanceof TextView) {
                ((TextView) group.getChildAt(1)).setTextColor(palette.textSecondary);
            }
        }
    }

    void refreshWelcomeSuggestions(
            @Nullable TourAgentModels.AgentContextSnapshot currentContext,
            @Nullable AppAgentBridge.LiveAppTelemetry liveTelemetry,
            boolean animate
    ) {
        if (callbacks.isDestroyed() || layoutDynamicSuggestions == null) return;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        List<String[]> items = new ArrayList<>();

        if (currentContext != null && !currentContext.animeName.isEmpty()) {
            String work = currentContext.animeName.trim();
            String shortWork = work.length() > 14 ? work.substring(0, 13) + "…" : work;
            String label = !currentContext.locationName.isEmpty()
                    ? "继续探索《" + shortWork + "》周边顺路机位"
                    : "整理《" + shortWork + "》精选半日巡礼路线";
            String prompt = !currentContext.locationName.isEmpty()
                    ? "基于当前《" + work + "》· " + currentContext.locationName + "，帮我查周边步行可达的同作品机位并给顺路建议"
                    : "帮我整理《" + work + "》的核心巡礼机位与顺路半日路线";
            items.add(new String[]{"✦ 当前上下文", label, prompt, "nearby_spots"});
        }

        if (liveTelemetry != null && items.size() < 2 && !liveTelemetry.travelPlans.isEmpty()) {
            AppAgentBridge.TravelPlanSummary plan = liveTelemetry.travelPlans.get(0);
            if (plan != null && !plan.name.isEmpty()) {
                String shortPlan = plan.name.length() > 14 ? plan.name.substring(0, 13) + "…" : plan.name;
                String sub = plan.stops.isEmpty()
                        ? "为「" + shortPlan + "」推荐首批顺路圣地"
                        : "优化待出行「" + shortPlan + "」的 " + plan.stops.size() + " 站顺序";
                String prompt = plan.stops.isEmpty()
                        ? "帮我为待出行计划「" + plan.name + "」推荐几个顺路的巡礼机位草案"
                        : "帮我检查待出行计划「" + plan.name + "」的站点顺序，给出更顺路的调整建议";
                items.add(new String[]{"待出行计划", sub, prompt, "plan_route"});
            }
        }

        if (liveTelemetry != null && items.size() < 2 && !liveTelemetry.recentDiaries.isEmpty()) {
            TourAgentModels.AgentDiaryDigest diary = liveTelemetry.recentDiaries.get(0);
            if (diary != null && !diary.work.isEmpty()) {
                String shortWork = diary.work.length() > 12 ? diary.work.substring(0, 11) + "…" : diary.work;
                String label = "回顾《" + shortWork + "》手帐并推荐未打卡机位";
                String prompt = "结合我最近打卡的《" + diary.work + "》手帐记录，总结足迹并推荐周边还没去过的同作机位";
                items.add(new String[]{"近期手帐", label, prompt, "summarize_diary"});
            }
        }

        if (new TourAuthSession(activity).isLoggedIn()) {
            items.add(new String[]{"我的行程", "查询、新建或管理待出行计划", "管理我的待出行计划", ""});
        }
        layoutDynamicSuggestions.removeAllViews();
        if (items.isEmpty()) {
            layoutDynamicSuggestions.setVisibility(View.GONE);
            return;
        }
        layoutDynamicSuggestions.setVisibility(View.VISIBLE);

        List<View> addedRows = new ArrayList<>();
        int glassFill = palette.isDark
                ? Color.argb(190, Color.red(palette.surfaceElevated), Color.green(palette.surfaceElevated), Color.blue(palette.surfaceElevated))
                : Color.argb(220, 255, 255, 255);
        int glassStroke = Color.argb(palette.isDark ? 160 : 120, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary));

        for (int i = 0; i < items.size(); i++) {
            final String tag = items.get(i)[0];
            final String title = items.get(i)[1];
            final String prompt = items.get(i)[2];
            final String intent = items.get(i)[3];

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setFocusable(true);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setCornerRadius(dp(15));
            rowBg.setColor(glassFill);
            rowBg.setStroke(Math.max(1, dp(1)), glassStroke);
            row.setBackground(rowBg);

            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rLp.topMargin = dp(8);
            row.setLayoutParams(rLp);

            TextView tvTag = new TextView(activity);
            tvTag.setText(tag);
            tvTag.setTextSize(10.5f);
            tvTag.setTypeface(null, Typeface.BOLD);
            tvTag.setTextColor(palette.primary);
            tvTag.setIncludeFontPadding(false);
            tvTag.setPadding(dp(8), dp(3), dp(8), dp(3));
            GradientDrawable tagBg = new GradientDrawable();
            tagBg.setCornerRadius(dp(99));
            tagBg.setColor(palette.softPrimaryBg);
            tvTag.setBackground(tagBg);
            row.addView(tvTag);

            TextView tvLabel = new TextView(activity);
            tvLabel.setText(title);
            tvLabel.setTextSize(12.5f);
            tvLabel.setTypeface(null, Typeface.BOLD);
            tvLabel.setTextColor(palette.textPrimary);
            tvLabel.setSingleLine(true);
            tvLabel.setEllipsize(TextUtils.TruncateAt.END);
            tvLabel.setIncludeFontPadding(false);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tLp.setMarginStart(dp(8));
            tLp.setMarginEnd(dp(6));
            row.addView(tvLabel, tLp);

            TextView tvArrow = new TextView(activity);
            tvArrow.setText("↗");
            tvArrow.setTextSize(13f);
            tvArrow.setTextColor(palette.primary);
            tvArrow.setIncludeFontPadding(false);
            row.addView(tvArrow);

            UiMotionHelper.attachSpringPress(row);
            row.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                callbacks.onSubmitPrompt(prompt, intent);
            });

            layoutDynamicSuggestions.addView(row);
            addedRows.add(row);
        }
        if (animate && cardWelcome != null && cardWelcome.getVisibility() == View.VISIBLE) {
            UiMotionHelper.staggerSpringPopInList(50L, addedRows);
        }
    }

    void appendSpotListCard(@NonNull LinearLayout layoutFeed, @NonNull TourAgentModels.AgentCard card) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        MaterialCardView box = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(6);
        box.setLayoutParams(lp);
        box.setTag(AppThemeStyler.TAG_GROUPED_CARD);
        box.setCardBackgroundColor(palette.surface);
        box.setRadius(dp(22));
        box.setCardElevation(0f);
        box.setStrokeColor(palette.stroke);
        box.setStrokeWidth(dp(1));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView title = new TextView(activity);
        title.setText(card.title.isEmpty() ? "周边推荐巡礼机位" : card.title);
        title.setTextColor(palette.textPrimary);
        title.setTextSize(14.5f);
        title.setTypeface(null, Typeface.BOLD);
        inner.addView(title);

        if (!card.subtitle.isEmpty()) {
            TextView sub = new TextView(activity);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(3);
            sub.setLayoutParams(subLp);
            sub.setText(card.subtitle);
            sub.setTextColor(palette.textSecondary);
            sub.setTextSize(12f);
            inner.addView(sub);
        }

        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsvLp.topMargin = dp(12);
        hsv.setLayoutParams(hsvLp);
        hsv.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LayoutInflater inflater = LayoutInflater.from(activity);
        List<View> spotCardViews = new ArrayList<>();
        AppAgentBridge.LiveAppTelemetry liveTelemetry = callbacks.getLiveTelemetry();

        for (TourAgentModels.AgentStopItem spot : card.spots) {
            View itemView = inflater.inflate(R.layout.item_agent_spot_card, row, false);
            ImageView ivThumb = itemView.findViewById(R.id.ivAgentSpotThumb);
            View thumbWrap = itemView.findViewById(R.id.layoutSpotThumbWrap);
            TextView tvEp = itemView.findViewById(R.id.tvAgentSpotEpisode);
            TextView tvCheckinBadge = itemView.findViewById(R.id.tvAgentSpotCheckinBadge);
            TextView tvCheckinInline = itemView.findViewById(R.id.tvAgentSpotCheckinInline);
            TextView tvName = itemView.findViewById(R.id.tvAgentSpotName);
            TextView tvWork = itemView.findViewById(R.id.tvAgentSpotWork);
            TextView tvMeta = itemView.findViewById(R.id.tvAgentSpotMeta);
            MaterialButton btnNav = itemView.findViewById(R.id.btnAgentSpotNavigate);
            MaterialButton btnAddCand = itemView.findViewById(R.id.btnAgentSpotAddCandidate);
            MaterialButton btnGhostCamera = itemView.findViewById(R.id.btnAgentSpotGhostCamera);

            tvName.setText(spot.name);
            tvName.setTextColor(palette.textPrimary);
            if (tvWork != null) {
                if (!spot.workName.isEmpty()) {
                    tvWork.setVisibility(View.VISIBLE);
                    tvWork.setText("《" + spot.workName + "》");
                    tvWork.setTextColor(palette.textSecondary);
                } else {
                    tvWork.setVisibility(View.GONE);
                }
            }
            String distLabel = spot.buildDistanceLabel();
            tvMeta.setText(!distLabel.isEmpty() ? distLabel : (spot.address.isEmpty() ? "同作实景机位" : spot.address));
            tvMeta.setTextColor(palette.primary);

            if (!spot.episode.isEmpty()) {
                tvEp.setVisibility(View.VISIBLE);
                tvEp.setText(spot.episode);
            } else {
                tvEp.setVisibility(View.GONE);
            }

            boolean hasThumb = !spot.imageUrl.isEmpty();
            if (hasThumb) {
                thumbWrap.setVisibility(View.VISIBLE);
                Glide.with(activity).load(spot.imageUrl).centerCrop().into(ivThumb);
            } else {
                thumbWrap.setVisibility(View.GONE);
            }

            boolean checkedIn = isSpotCheckedInDiary(spot, liveTelemetry);
            boolean showCheckinState = checkedIn || (liveTelemetry != null && liveTelemetry.totalDiaryCount > 0);
            TextView activeBadge = hasThumb ? tvCheckinBadge : tvCheckinInline;
            TextView inactiveBadge = hasThumb ? tvCheckinInline : tvCheckinBadge;
            if (inactiveBadge != null) inactiveBadge.setVisibility(View.GONE);
            if (activeBadge != null) {
                if (showCheckinState) {
                    activeBadge.setVisibility(View.VISIBLE);
                    activeBadge.setText(checkedIn ? "✓ 已打卡" : "未打卡");
                    GradientDrawable badgeBg = new GradientDrawable();
                    badgeBg.setCornerRadius(dp(99));
                    if (checkedIn) {
                        badgeBg.setColor(palette.isDark ? Color.parseColor("#CC143127") : Color.parseColor("#E6E3F9F0"));
                        badgeBg.setStroke(Math.max(1, dp(1)), palette.isDark ? Color.parseColor("#1F634D") : Color.parseColor("#86EFAC"));
                        activeBadge.setTextColor(palette.isDark ? Color.parseColor("#34D399") : Color.parseColor("#047857"));
                    } else {
                        badgeBg.setColor(hasThumb ? Color.parseColor("#990F172A") : palette.surface);
                        if (!hasThumb) {
                            badgeBg.setStroke(Math.max(1, dp(1)), palette.stroke);
                        }
                        activeBadge.setTextColor(hasThumb ? Color.WHITE : palette.textSecondary);
                    }
                    activeBadge.setBackground(badgeBg);
                } else {
                    activeBadge.setVisibility(View.GONE);
                }
            }

            if (itemView instanceof MaterialCardView) {
                MaterialCardView mc = (MaterialCardView) itemView;
                mc.setCardBackgroundColor(palette.surfaceElevated);
                mc.setStrokeColor(palette.stroke);
            }
            btnNav.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnNav.setTextColor(palette.primary);
            btnNav.setIconTint(ColorStateList.valueOf(palette.primary));
            UiMotionHelper.attachSpringPress(btnNav);
            btnNav.setOnClickListener(v -> openExternalNavigation(spot));

            if (btnAddCand != null) {
                btnAddCand.setBackgroundTintList(ColorStateList.valueOf(palette.surface));
                btnAddCand.setTextColor(palette.textPrimary);
                btnAddCand.setStrokeColor(ColorStateList.valueOf(palette.stroke));
                UiMotionHelper.attachSpringPress(btnAddCand);
                btnAddCand.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    String workHint = spot.workName.isEmpty() ? "" : ("（《" + spot.workName + "》）");
                    callbacks.onSubmitPrompt(
                            "把「" + spot.name + "」" + workHint + "加入候选巡礼路线，帮我看看怎么顺路衔接",
                            "plan_route"
                    );
                });
            }

            if (btnGhostCamera != null) {
                btnGhostCamera.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
                btnGhostCamera.setTextColor(palette.primary);
                btnGhostCamera.setIconTint(ColorStateList.valueOf(palette.primary));
                btnGhostCamera.setStrokeColor(ColorStateList.valueOf(palette.stroke));
                UiMotionHelper.attachSpringPress(btnGhostCamera);
                btnGhostCamera.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    openGhostCameraForSpot(spot);
                });
            }

            row.addView(itemView);
            spotCardViews.add(itemView);
        }

        hsv.addView(row);
        inner.addView(hsv);
        box.addView(inner);
        layoutFeed.addView(box);
        UiMotionHelper.springPopIn(box, 20L);
        UiMotionHelper.staggerSpringPopInList(65L, spotCardViews);
    }

    private boolean isSpotCheckedInDiary(
            @NonNull TourAgentModels.AgentStopItem spot,
            @Nullable AppAgentBridge.LiveAppTelemetry liveTelemetry
    ) {
        if (liveTelemetry == null || liveTelemetry.recentDiaries.isEmpty()) {
            return false;
        }
        String spotName = spot.name.trim().toLowerCase(Locale.ROOT);
        if (spotName.isEmpty()) return false;
        for (TourAgentModels.AgentDiaryDigest diary : liveTelemetry.recentDiaries) {
            if (diary == null) continue;
            String loc = diary.location.trim().toLowerCase(Locale.ROOT);
            if (loc.isEmpty()) continue;
            if (loc.contains(spotName) || spotName.contains(loc)) {
                return true;
            }
        }
        return false;
    }

    void openGhostCameraForSpot(@NonNull TourAgentModels.AgentStopItem spot) {
        Intent cameraIntent = new Intent(activity, GhostOverlayCameraActivity.class);
        if (!spot.imageUrl.isEmpty()) {
            cameraIntent.putExtra(GhostOverlayCameraActivity.EXTRA_REFERENCE_URL, spot.imageUrl);
        }
        cameraIntent.putExtra(
                GhostOverlayCameraActivity.EXTRA_SPOT_TITLE,
                spot.name.isEmpty() ? "圣地同款实拍" : spot.name
        );
        String subtitle;
        if (!spot.workName.isEmpty() && !spot.episode.isEmpty()) {
            subtitle = "《" + spot.workName + "》 · " + spot.episode;
        } else if (!spot.workName.isEmpty()) {
            subtitle = "《" + spot.workName + "》";
        } else if (!spot.episode.isEmpty()) {
            subtitle = spot.episode;
        } else {
            subtitle = spot.address;
        }
        if (!subtitle.isEmpty()) {
            cameraIntent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_SUBTITLE, subtitle);
        }
        cameraIntent.putExtra(GhostOverlayCameraActivity.EXTRA_OPEN_IN_HOME_ON_CAPTURE, true);
        activity.startActivity(cameraIntent);
    }

    void openExternalNavigation(@NonNull TourAgentModels.AgentStopItem spot) {
        try {
            String query = spot.hasCoordinates()
                    ? String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                    spot.latitude, spot.longitude, spot.latitude, spot.longitude, Uri.encode(spot.name))
                    : "geo:0,0?q=" + Uri.encode(spot.name + (spot.address.isEmpty() ? "" : " " + spot.address));
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(query));
            activity.startActivity(mapIntent);
        } catch (Exception e) {
            Toast.makeText(activity, "未找到可用的地图导航应用", Toast.LENGTH_SHORT).show();
        }
    }

    void hideActiveFollowUpStrip() {
        if (activeFollowUpStrip != null) {
            activeFollowUpStrip.setVisibility(View.GONE);
            activeFollowUpStrip = null;
        }
    }

    void appendContextualFollowUpStrip(
            @NonNull LinearLayout layoutFeed,
            @NonNull String replyText,
            @NonNull List<TourAgentModels.AgentCard> cards
    ) {
        hideActiveFollowUpStrip();
        List<String> prompts = buildContextualFollowUps(replyText, cards);
        if (prompts.isEmpty()) return;

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = dp(2);
        hLp.bottomMargin = dp(8);
        hsv.setLayoutParams(hLp);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        List<View> chipViews = new ArrayList<>();

        for (int i = 0; i < prompts.size(); i++) {
            final String prompt = prompts.get(i);
            TextView chip = new TextView(activity);
            chip.setText("✦ " + prompt);
            chip.setTextSize(12f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setTextColor(palette.primary);
            chip.setPadding(dp(12), dp(7), dp(12), dp(7));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(99));
            bg.setColor(palette.surface);
            bg.setStroke(dp(1), palette.stroke);
            chip.setBackground(bg);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) cLp.leftMargin = dp(8);
            chip.setLayoutParams(cLp);
            chip.setClickable(true);
            chip.setFocusable(true);
            UiMotionHelper.attachSpringPress(chip);
            chip.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                callbacks.onSubmitPrompt(prompt, "");
            });
            row.addView(chip);
            chipViews.add(chip);
        }

        hsv.addView(row);
        layoutFeed.addView(hsv);
        activeFollowUpStrip = hsv;
        UiMotionHelper.staggerSpringPopInList(45L, chipViews);
    }

    @NonNull
    private List<String> buildContextualFollowUps(
            @NonNull String replyText,
            @NonNull List<TourAgentModels.AgentCard> cards
    ) {
        List<String> out = new ArrayList<>();
        boolean hasSpotOrRoute = false;
        boolean hasProposal = false;
        for (TourAgentModels.AgentCard c : cards) {
            if (c == null) continue;
            if ("spot_list".equals(c.type) || "route_draft".equals(c.type)) hasSpotOrRoute = true;
            if ("action_proposal".equals(c.type)) hasProposal = true;
        }
        if (hasProposal) {
            out.add("按黄金光线时段再优化顺序");
            out.add("补充沿途休息与咖啡补给点");
            out.add("整理拍摄器材与机位贴士");
        } else if (hasSpotOrRoute || replyText.contains("步行") || replyText.contains("路线") || replyText.contains("顺路")) {
            out.add("帮我加入待出行行程");
            out.add("按黄金光线重排先后顺序");
            out.add("看看每个机位的最佳构图角度");
        } else if (replyText.contains("手帐") || replyText.contains("打卡") || replyText.contains("足迹")) {
            out.add("列出周边还没打卡的同作机位");
            out.add("顺路排一份下次补拍半日行程");
        } else {
            out.add("查附近步行可达的同作品机位");
            out.add("按顺路顺序排个半日行程");
            out.add("这个场景什么光线拍最还原？");
        }
        return out;
    }

    private int dp(int value) {
        return AgentComposerDockHelper.dp(activity, value);
    }
}
