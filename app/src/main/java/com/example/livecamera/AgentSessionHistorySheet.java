package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Theme-aware Material 3 BottomSheetDialog for browsing historical Agent conversations,
 * live searching, and organizing conversations into custom color-tagged pilgrimage projects.
 */
public final class AgentSessionHistorySheet {

    private AgentSessionHistorySheet() {
    }

    public interface SessionCallbacks {
        void onSelectSession(@NonNull AgentSessionStore.SavedSession session);

        void onNewSession(@NonNull String initialProjectId);

        void onActiveSessionChanged(@Nullable AgentSessionStore.SavedSession updatedOrNull);

        default void onSheetDismissed() {
        }
    }

    private interface ProjectCreatedCallback {
        void onProjectCreated(@NonNull AgentSessionStore.AgentProject project);
    }

    public static void show(
            @NonNull Activity activity,
            @NonNull AgentSessionStore store,
            @Nullable String appUserId,
            @Nullable String activeSessionId,
            @NonNull SessionCallbacks callbacks
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final String cleanActiveId = activeSessionId == null ? "" : activeSessionId.trim();

        // null = 全部, "" = 未归类, non-empty = custom project id
        final String[] selectedProjectFilter = {null};
        final String[] currentSearchQuery = {""};
        final Runnable[] refreshHolder = new Runnable[1];

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 24));
        AppThemeStyler.applyToBottomSheet(activity, root);

        root.addView(createDragHandle(activity, palette));

        // 1. Header row: Title + 「＋ 新建项目」 + 「＋ 新对话」
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerLp.bottomMargin = dp(activity, 12);
        headerRow.setLayoutParams(headerLp);

        TextView tvHeaderTitle = new TextView(activity);
        tvHeaderTitle.setText("历史会话与项目");
        tvHeaderTitle.setTextColor(palette.textPrimary);
        tvHeaderTitle.setTextSize(18f);
        tvHeaderTitle.setTypeface(null, Typeface.BOLD);
        tvHeaderTitle.setSingleLine(true);
        tvHeaderTitle.setEllipsize(TextUtils.TruncateAt.END);
        headerRow.addView(tvHeaderTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialButton btnCreateProject = createHeaderCompactButton(
                activity,
                "＋ 新建项目",
                palette.primary,
                palette.softPrimaryBg,
                withAlpha(palette.primary, palette.isDark ? 115 : 80)
        );
        LinearLayout.LayoutParams createProjLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        createProjLp.setMarginStart(dp(activity, 6));
        btnCreateProject.setLayoutParams(createProjLp);
        headerRow.addView(btnCreateProject);

        MaterialButton btnNewChat = createHeaderCompactButton(
                activity,
                "＋ 新对话",
                Color.WHITE,
                palette.primary,
                palette.primary
        );
        LinearLayout.LayoutParams newChatLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        newChatLp.setMarginStart(dp(activity, 6));
        btnNewChat.setLayoutParams(newChatLp);
        headerRow.addView(btnNewChat);

        root.addView(headerRow);

        // 2. Search input bar
        LinearLayout searchWrap = new LinearLayout(activity);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setPadding(dp(activity, 12), dp(activity, 2), dp(activity, 8), dp(activity, 2));
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setShape(GradientDrawable.RECTANGLE);
        searchBg.setCornerRadius(dp(activity, 14));
        searchBg.setColor(palette.surfaceElevated);
        searchBg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
        searchWrap.setBackground(searchBg);
        LinearLayout.LayoutParams searchWrapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchWrapLp.bottomMargin = dp(activity, 10);
        searchWrap.setLayoutParams(searchWrapLp);

        final EditText etSearch = new EditText(activity);
        etSearch.setHint("搜索对话标题、项目或内容…");
        etSearch.setTextColor(palette.textPrimary);
        etSearch.setHintTextColor(palette.textSecondary);
        etSearch.setTextSize(13.8f);
        etSearch.setSingleLine(true);
        etSearch.setInputType(InputType.TYPE_CLASS_TEXT);
        etSearch.setBackground(null);
        etSearch.setPadding(0, dp(activity, 9), dp(activity, 6), dp(activity, 9));
        searchWrap.addView(etSearch, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView btnClearSearch = new TextView(activity);
        btnClearSearch.setText("×");
        btnClearSearch.setTextColor(palette.textSecondary);
        btnClearSearch.setTextSize(16f);
        btnClearSearch.setTypeface(null, Typeface.BOLD);
        btnClearSearch.setGravity(Gravity.CENTER);
        btnClearSearch.setPadding(dp(activity, 8), dp(activity, 4), dp(activity, 8), dp(activity, 4));
        btnClearSearch.setVisibility(View.GONE);
        btnClearSearch.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            etSearch.setText("");
        });
        searchWrap.addView(btnClearSearch);

        root.addView(searchWrap);

        // 3. Horizontal scrollable project filter chips
        HorizontalScrollView chipScroll = new HorizontalScrollView(activity);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chipScroll.setClipToPadding(false);
        LinearLayout.LayoutParams chipScrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipScrollLp.bottomMargin = dp(activity, 8);
        chipScroll.setLayoutParams(chipScrollLp);

        final LinearLayout chipRow = new LinearLayout(activity);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        chipScroll.addView(chipRow);
        root.addView(chipScroll);

        // Selected custom project management bar (visible when a custom project chip is active)
        final LinearLayout projectManageBar = new LinearLayout(activity);
        projectManageBar.setOrientation(LinearLayout.HORIZONTAL);
        projectManageBar.setGravity(Gravity.CENTER_VERTICAL);
        projectManageBar.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        GradientDrawable pmBg = new GradientDrawable();
        pmBg.setCornerRadius(dp(activity, 12));
        pmBg.setColor(palette.surfaceElevated);
        pmBg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
        projectManageBar.setBackground(pmBg);
        LinearLayout.LayoutParams pmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pmLp.bottomMargin = dp(activity, 10);
        projectManageBar.setLayoutParams(pmLp);
        projectManageBar.setVisibility(View.GONE);
        root.addView(projectManageBar);

        // 4. Scrollable session list container
        final LinearLayout listContainer = AppThemeStyler.createSheetScrollContainer(activity, root);

        refreshHolder[0] = () -> {
            if (isActivityUnavailable(activity)) {
                return;
            }
            List<AgentSessionStore.AgentProject> projects = store.listProjects(appUserId);
            List<AgentSessionStore.SavedSession> allSessions = store.listSessions(appUserId);

            Map<String, AgentSessionStore.AgentProject> projectById = new HashMap<>();
            for (AgentSessionStore.AgentProject p : projects) {
                projectById.put(p.id, p);
            }

            // Reset filter to 全部 if the selected custom project was deleted
            if (selectedProjectFilter[0] != null
                    && !selectedProjectFilter[0].isEmpty()
                    && !projectById.containsKey(selectedProjectFilter[0])) {
                selectedProjectFilter[0] = null;
            }

            int totalCount = allSessions.size();
            int unassignedCount = 0;
            Map<String, Integer> countByProject = new HashMap<>();
            for (AgentSessionStore.SavedSession s : allSessions) {
                if (s.projectId.isEmpty() || !projectById.containsKey(s.projectId)) {
                    unassignedCount++;
                } else {
                    Integer prev = countByProject.get(s.projectId);
                    countByProject.put(s.projectId, prev == null ? 1 : prev + 1);
                }
            }

            // Render project filter chips
            chipRow.removeAllViews();
            View chipAll = createFilterChip(
                    activity,
                    palette,
                    "全部 (" + totalCount + ")",
                    null,
                    selectedProjectFilter[0] == null
            );
            chipAll.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                selectedProjectFilter[0] = null;
                refreshHolder[0].run();
            });
            addChipWithSpacing(activity, chipRow, chipAll);

            View chipUnassigned = createFilterChip(
                    activity,
                    palette,
                    "未归类 (" + unassignedCount + ")",
                    null,
                    "".equals(selectedProjectFilter[0])
            );
            chipUnassigned.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                selectedProjectFilter[0] = "";
                refreshHolder[0].run();
            });
            addChipWithSpacing(activity, chipRow, chipUnassigned);

            for (AgentSessionStore.AgentProject proj : projects) {
                Integer c = countByProject.get(proj.id);
                int projCount = c == null ? 0 : c;
                boolean isSelected = proj.id.equals(selectedProjectFilter[0]);
                int dotColor = parseProjectColor(proj.colorHex, palette.primary);
                View projChip = createFilterChip(
                        activity,
                        palette,
                        proj.name + " (" + projCount + ")",
                        dotColor,
                        isSelected
                );
                projChip.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    selectedProjectFilter[0] = proj.id;
                    refreshHolder[0].run();
                });
                projChip.setOnLongClickListener(v -> {
                    UiMotionHelper.tick(v);
                    showManageProjectSheet(
                            activity,
                            store,
                            appUserId,
                            proj,
                            cleanActiveId,
                            selectedProjectFilter,
                            callbacks,
                            refreshHolder[0]
                    );
                    return true;
                });
                addChipWithSpacing(activity, chipRow, projChip);
            }

            // Render selected custom project management bar
            AgentSessionStore.AgentProject activeFilterProj =
                    (selectedProjectFilter[0] != null && !selectedProjectFilter[0].isEmpty())
                            ? projectById.get(selectedProjectFilter[0])
                            : null;
            projectManageBar.removeAllViews();
            if (activeFilterProj != null) {
                projectManageBar.setVisibility(View.VISIBLE);
                int projColor = parseProjectColor(activeFilterProj.colorHex, palette.primary);

                View dot = createColorDotView(activity, projColor, 9);
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(activity, 9), dp(activity, 9));
                dotLp.setMarginEnd(dp(activity, 8));
                projectManageBar.addView(dot, dotLp);

                TextView tvProjInfo = new TextView(activity);
                tvProjInfo.setText("项目：" + activeFilterProj.name);
                tvProjInfo.setTextColor(palette.textPrimary);
                tvProjInfo.setTextSize(12.8f);
                tvProjInfo.setTypeface(null, Typeface.BOLD);
                tvProjInfo.setSingleLine(true);
                tvProjInfo.setEllipsize(TextUtils.TruncateAt.END);
                projectManageBar.addView(tvProjInfo, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView btnManageProj = createInlineActionPill(
                        activity,
                        "管理项目",
                        palette.primary,
                        palette.softPrimaryBg,
                        withAlpha(palette.primary, palette.isDark ? 110 : 75)
                );
                btnManageProj.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    showManageProjectSheet(
                            activity,
                            store,
                            appUserId,
                            activeFilterProj,
                            cleanActiveId,
                            selectedProjectFilter,
                            callbacks,
                            refreshHolder[0]
                    );
                });
                projectManageBar.addView(btnManageProj);
            } else {
                projectManageBar.setVisibility(View.GONE);
            }

            // Render filtered session cards
            List<AgentSessionStore.SavedSession> filtered = store.filterSessions(
                    appUserId,
                    selectedProjectFilter[0],
                    currentSearchQuery[0]
            );
            listContainer.removeAllViews();
            if (filtered.isEmpty()) {
                listContainer.addView(createEmptyStateCard(
                        activity,
                        palette,
                        !currentSearchQuery[0].trim().isEmpty(),
                        selectedProjectFilter[0] != null
                ));
                return;
            }

            for (AgentSessionStore.SavedSession session : filtered) {
                boolean isCurrent = !cleanActiveId.isEmpty() && cleanActiveId.equals(session.sessionId);
                AgentSessionStore.AgentProject sessionProj =
                        session.projectId.isEmpty() ? null : projectById.get(session.projectId);
                View card = createSessionCard(
                        activity,
                        palette,
                        store,
                        appUserId,
                        session,
                        sessionProj,
                        isCurrent,
                        dialog,
                        callbacks,
                        refreshHolder[0]
                );
                listContainer.addView(card);
            }
        };

        btnCreateProject.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showCreateProjectSheet(activity, store, appUserId, false, created -> {
                selectedProjectFilter[0] = created.id;
                refreshHolder[0].run();
                Toast.makeText(activity, "已新建项目：「" + created.name + "」", Toast.LENGTH_SHORT).show();
            });
        });

        btnNewChat.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            String initialProj = (selectedProjectFilter[0] != null
                    && !selectedProjectFilter[0].isEmpty()
                    && store.findProject(appUserId, selectedProjectFilter[0]) != null)
                    ? selectedProjectFilter[0]
                    : "";
            dialog.dismiss();
            callbacks.onNewSession(initialProj);
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s == null ? "" : s.toString();
                currentSearchQuery[0] = q;
                btnClearSearch.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                refreshHolder[0].run();
            }
        });

        refreshHolder[0].run();

        dialog.setOnDismissListener(d -> callbacks.onSheetDismissed());
        configureSoftInputResize(dialog);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    // =========================================================================
    // Session Card & Empty State Builders
    // =========================================================================

    @NonNull
    private static View createSessionCard(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull AgentSessionStore store,
            @Nullable String appUserId,
            @NonNull AgentSessionStore.SavedSession session,
            @Nullable AgentSessionStore.AgentProject project,
            boolean isCurrent,
            @NonNull BottomSheetDialog parentDialog,
            @NonNull SessionCallbacks callbacks,
            @NonNull Runnable onRefresh
    ) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(activity, 10);
        card.setLayoutParams(cardLp);
        card.setRadius(dp(activity, 18));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(isCurrent ? palette.softPrimaryBg : palette.surfaceElevated);
        card.setStrokeColor(isCurrent ? palette.primary : palette.stroke);
        card.setStrokeWidth(dp(activity, isCurrent ? 2 : 1));
        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 11));

        // Top badges row: [当前] [置顶] [● 项目名 / 未归类]
        LinearLayout badgeRow = new LinearLayout(activity);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.bottomMargin = dp(activity, 6);
        badgeRow.setLayoutParams(brLp);

        if (isCurrent) {
            TextView tvCurrent = createPillBadge(activity, "当前", Color.WHITE, palette.primary);
            addBadgeWithSpacing(activity, badgeRow, tvCurrent);
        }
        if (session.pinned) {
            TextView tvPinned = createPillBadge(
                    activity,
                    "置顶",
                    amberTextColor(palette),
                    amberBgColor(palette)
            );
            addBadgeWithSpacing(activity, badgeRow, tvPinned);
        }
        if (project != null) {
            int projColor = parseProjectColor(project.colorHex, palette.primary);
            int projBg = withAlpha(projColor, palette.isDark ? 56 : 30);
            int projFg = palette.isDark ? lightenForDarkMode(projColor) : projColor;
            TextView tvProj = createPillBadge(activity, "● " + project.name, projFg, projBg);
            addBadgeWithSpacing(activity, badgeRow, tvProj);
        } else {
            TextView tvUnassigned = createPillBadge(
                    activity,
                    "未归类",
                    palette.textSecondary,
                    palette.surface
            );
            addBadgeWithSpacing(activity, badgeRow, tvUnassigned);
        }
        inner.addView(badgeRow);

        // Title
        TextView tvTitle = new TextView(activity);
        tvTitle.setText(session.title.isEmpty() ? AgentSessionStore.DEFAULT_SESSION_TITLE : session.title);
        tvTitle.setTextColor(isCurrent ? palette.primary : palette.textPrimary);
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setMaxLines(2);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        inner.addView(tvTitle);

        // 1-line previewText
        TextView tvPreview = new TextView(activity);
        tvPreview.setText(session.previewText.isEmpty() ? "点击继续查看完整巡礼对话" : session.previewText);
        tvPreview.setTextColor(palette.textBody);
        tvPreview.setTextSize(12.8f);
        tvPreview.setSingleLine(true);
        tvPreview.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prevLp.topMargin = dp(activity, 4);
        inner.addView(tvPreview, prevLp);

        // Turn count + formatted updatedAt
        TextView tvMeta = new TextView(activity);
        int turns = countConversationTurns(session);
        String formattedTime = PaMobileModels.formatDisplayTime(session.updatedAtIso);
        String metaText = formattedTime.isEmpty()
                ? (turns + " 轮对话")
                : (turns + " 轮对话 · " + formattedTime);
        tvMeta.setText(metaText);
        tvMeta.setTextColor(palette.textSecondary);
        tvMeta.setTextSize(11.5f);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(activity, 4);
        inner.addView(tvMeta, metaLp);

        // Hairline divider before inline action buttons
        View divider = new View(activity);
        divider.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 110 : 140));
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
        divLp.topMargin = dp(activity, 9);
        divLp.bottomMargin = dp(activity, 8);
        inner.addView(divider, divLp);

        // Inline compact action buttons: 归入项目 | 重命名 | 置顶/取消置顶 | 删除
        TextView btnAssign = createInlineActionPill(
                activity,
                "归入项目",
                palette.primary,
                palette.surface,
                palette.stroke
        );
        btnAssign.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showAssignProjectSheet(
                    activity,
                    store,
                    appUserId,
                    session,
                    isCurrent,
                    callbacks,
                    onRefresh
            );
        });

        TextView btnRename = createInlineActionPill(
                activity,
                "重命名",
                palette.textPrimary,
                palette.surface,
                palette.stroke
        );
        btnRename.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showRenameSessionSheet(
                    activity,
                    store,
                    appUserId,
                    session,
                    isCurrent,
                    callbacks,
                    onRefresh
            );
        });

        TextView btnPin = createInlineActionPill(
                activity,
                session.pinned ? "取消置顶" : "置顶",
                session.pinned ? amberTextColor(palette) : palette.textPrimary,
                session.pinned ? amberBgColor(palette) : palette.surface,
                session.pinned ? amberStrokeColor(palette) : palette.stroke
        );
        btnPin.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            boolean toggled = store.toggleSessionPinned(appUserId, session.sessionId);
            if (toggled) {
                if (isCurrent) {
                    AgentSessionStore.SavedSession updated = store.getSession(appUserId, session.sessionId);
                    if (updated != null) {
                        callbacks.onActiveSessionChanged(updated);
                    }
                }
                onRefresh.run();
            }
        });

        TextView btnDelete = createInlineActionPill(
                activity,
                "删除",
                dangerTextColor(palette),
                dangerBgColor(palette),
                dangerStrokeColor(palette)
        );
        btnDelete.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showDeleteSessionConfirmSheet(
                    activity,
                    store,
                    appUserId,
                    session,
                    isCurrent,
                    callbacks,
                    onRefresh
            );
        });

        boolean largeFont = activity.getResources().getConfiguration().fontScale >= 1.25f;
        if (largeFont) {
            LinearLayout actionRow1 = new LinearLayout(activity);
            actionRow1.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            r1Lp.bottomMargin = dp(activity, 6);
            actionRow1.setLayoutParams(r1Lp);
            addWeightedAction(activity, actionRow1, btnAssign, true);
            addWeightedAction(activity, actionRow1, btnRename, false);
            inner.addView(actionRow1);

            LinearLayout actionRow2 = new LinearLayout(activity);
            actionRow2.setOrientation(LinearLayout.HORIZONTAL);
            addWeightedAction(activity, actionRow2, btnPin, true);
            addWeightedAction(activity, actionRow2, btnDelete, false);
            inner.addView(actionRow2);
        } else {
            LinearLayout actionRow = new LinearLayout(activity);
            actionRow.setOrientation(LinearLayout.HORIZONTAL);
            actionRow.setGravity(Gravity.CENTER_VERTICAL);
            addActionPillWithGap(activity, actionRow, btnAssign);
            addActionPillWithGap(activity, actionRow, btnRename);
            addActionPillWithGap(activity, actionRow, btnPin);
            View spacer = new View(activity);
            actionRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            actionRow.addView(btnDelete);
            inner.addView(actionRow);
        }

        card.addView(inner);
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            AgentSessionStore.SavedSession fresh = store.getSession(appUserId, session.sessionId);
            parentDialog.dismiss();
            callbacks.onSelectSession(fresh != null ? fresh : session);
        });
        return card;
    }

    @NonNull
    private static View createEmptyStateCard(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            boolean hasSearchQuery,
            boolean hasProjectFilter
    ) {
        MaterialCardView card = new MaterialCardView(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(context, 6);
        lp.bottomMargin = dp(context, 10);
        card.setLayoutParams(lp);
        card.setRadius(dp(context, 18));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(palette.surfaceElevated);
        card.setStrokeColor(palette.stroke);
        card.setStrokeWidth(Math.max(1, dp(context, 1)));

        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        inner.setPadding(dp(context, 20), dp(context, 26), dp(context, 20), dp(context, 26));

        TextView tvTitle = new TextView(context);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setGravity(Gravity.CENTER);

        TextView tvSub = new TextView(context);
        tvSub.setTextColor(palette.textSecondary);
        tvSub.setTextSize(12.5f);
        tvSub.setGravity(Gravity.CENTER);
        tvSub.setLineSpacing(dp(context, 3), 1f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(context, 6);

        if (hasSearchQuery) {
            tvTitle.setText("没有找到匹配的历史对话");
            tvSub.setText("换个作品名、地点关键词试试，或切换上方的项目分类标签。");
        } else if (hasProjectFilter) {
            tvTitle.setText("该分类下还没有对话记录");
            tvSub.setText("可点击右上角「＋ 新对话」在此项目下开始交流，或从其他对话点击「归入项目」。");
        } else {
            tvTitle.setText("还没有保存的历史对话");
            tvSub.setText("向巡礼助手发送第一条消息后，对话会自动保存在这里，支持按作品或行程项目归类。");
        }

        inner.addView(tvTitle);
        inner.addView(tvSub, subLp);
        card.addView(inner);
        return card;
    }

    // =========================================================================
    // Sub-Sheets: Create Project, Manage Project, Assign Project, Rename, Delete
    // =========================================================================

    private static void showCreateProjectSheet(
            @NonNull Activity activity,
            @NonNull AgentSessionStore store,
            @Nullable String appUserId,
            boolean forImmediateAssign,
            @NonNull ProjectCreatedCallback callback
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSecondarySheetRoot(
                activity,
                palette,
                forImmediateAssign ? "新建项目并归入当前对话" : "新建巡礼项目",
                "按作品、目的地城市或出行计划分类整理对话记录"
        );

        root.addView(createFieldLabel(activity, palette, "项目名称"));
        final EditText etName = createStyledInput(
                activity,
                palette,
                "例如：东京秋叶原巡礼、京都吹响圣地",
                "",
                AgentSessionStore.MAX_PROJECT_NAME_LENGTH
        );
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = dp(activity, 6);
        nameLp.bottomMargin = dp(activity, 14);
        root.addView(etName, nameLp);

        root.addView(createFieldLabel(activity, palette, "项目标识配色"));
        final String[] selectedColorHex = {AgentSessionStore.PROJECT_COLOR_PALETTE.get(0)};
        final LinearLayout colorRow = new LinearLayout(activity);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams colorRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colorRowLp.topMargin = dp(activity, 8);
        colorRowLp.bottomMargin = dp(activity, 18);
        colorRow.setLayoutParams(colorRowLp);

        final Runnable[] renderSwatches = new Runnable[1];
        renderSwatches[0] = () -> {
            colorRow.removeAllViews();
            List<String> hexPalette = AgentSessionStore.PROJECT_COLOR_PALETTE;
            for (int i = 0; i < hexPalette.size(); i++) {
                final String hex = hexPalette.get(i);
                boolean chosen = hex.equalsIgnoreCase(selectedColorHex[0]);
                int colorInt = parseProjectColor(hex, palette.primary);

                TextView swatch = new TextView(activity);
                swatch.setGravity(Gravity.CENTER);
                swatch.setText(chosen ? "✓" : "");
                swatch.setTextColor(Color.WHITE);
                swatch.setTextSize(14f);
                swatch.setTypeface(null, Typeface.BOLD);

                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(colorInt);
                if (chosen) {
                    circle.setStroke(dp(activity, 3), palette.textPrimary);
                } else {
                    circle.setStroke(Math.max(1, dp(activity, 1)), withAlpha(palette.stroke, 180));
                }
                swatch.setBackground(circle);

                LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                        dp(activity, 38), dp(activity, 38));
                if (i < hexPalette.size() - 1) {
                    swLp.setMarginEnd(dp(activity, 12));
                }
                UiMotionHelper.attachSpringPress(swatch);
                swatch.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    selectedColorHex[0] = hex;
                    renderSwatches[0].run();
                });
                colorRow.addView(swatch, swLp);
            }
        };
        renderSwatches[0].run();
        root.addView(colorRow);

        LinearLayout btnRow = createActionButtonsRow(activity);
        MaterialButton btnCancel = createSecondarySheetButton(activity, palette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnConfirm = createPrimarySheetButton(
                activity,
                palette,
                forImmediateAssign ? "创建并归入" : "创建项目"
        );
        btnConfirm.setOnClickListener(v -> {
            String name = readTrimmed(etName);
            if (name.isEmpty()) {
                UiMotionHelper.shakeError(etName);
                Toast.makeText(activity, "请输入项目名称", Toast.LENGTH_SHORT).show();
                return;
            }
            UiMotionHelper.confirm(v);
            AgentSessionStore.AgentProject created = store.createProject(appUserId, name, selectedColorHex[0]);
            dialog.dismiss();
            callback.onProjectCreated(created);
        });
        addDialogButtonsPair(activity, btnRow, btnCancel, btnConfirm);
        root.addView(btnRow);

        configureSoftInputResize(dialog);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static void showManageProjectSheet(
            @NonNull Activity activity,
            @NonNull AgentSessionStore store,
            @Nullable String appUserId,
            @NonNull AgentSessionStore.AgentProject project,
            @NonNull String activeSessionId,
            @NonNull String[] selectedProjectFilter,
            @NonNull SessionCallbacks callbacks,
            @NonNull Runnable onRefresh
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSecondarySheetRoot(
                activity,
                palette,
                "管理项目 · " + project.name,
                "可修改项目名称，或移除项目标签（不会删除历史对话）"
        );

        root.addView(createFieldLabel(activity, palette, "重命名项目"));
        final EditText etRename = createStyledInput(
                activity,
                palette,
                "输入新的项目名称",
                project.name,
                AgentSessionStore.MAX_PROJECT_NAME_LENGTH
        );
        etRename.setSelection(etRename.getText().length());
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etLp.topMargin = dp(activity, 6);
        etLp.bottomMargin = dp(activity, 12);
        root.addView(etRename, etLp);

        MaterialButton btnSaveRename = createPrimarySheetButton(activity, palette, "重命名项目");
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.bottomMargin = dp(activity, 10);
        btnSaveRename.setLayoutParams(saveLp);
        btnSaveRename.setOnClickListener(v -> {
            String newName = readTrimmed(etRename);
            if (newName.isEmpty()) {
                UiMotionHelper.shakeError(etRename);
                Toast.makeText(activity, "项目名称不能为空", Toast.LENGTH_SHORT).show();
                return;
            }
            boolean ok = store.renameProject(appUserId, project.id, newName);
            if (!ok) {
                UiMotionHelper.shakeError(etRename);
                Toast.makeText(activity, "已存在同名项目，请换一个名称", Toast.LENGTH_SHORT).show();
                return;
            }
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            if (!activeSessionId.isEmpty()) {
                AgentSessionStore.SavedSession updatedActive = store.getSession(appUserId, activeSessionId);
                if (updatedActive != null) {
                    callbacks.onActiveSessionChanged(updatedActive);
                }
            }
            onRefresh.run();
            Toast.makeText(activity, "项目已重命名为「" + newName + "」", Toast.LENGTH_SHORT).show();
        });
        root.addView(btnSaveRename);

        MaterialButton btnDeleteProject = createDangerSheetButton(activity, palette, "删除项目");
        btnDeleteProject.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        btnDeleteProject.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
            showDeleteProjectConfirmSheet(
                    activity,
                    store,
                    appUserId,
                    project,
                    activeSessionId,
                    selectedProjectFilter,
                    callbacks,
                    onRefresh
            );
        });
        root.addView(btnDeleteProject);

        configureSoftInputResize(dialog);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static void showDeleteProjectConfirmSheet(
            @NonNull Activity activity,
            @NonNull AgentSessionStore store,
            @Nullable String appUserId,
            @NonNull AgentSessionStore.AgentProject project,
            @NonNull String activeSessionId,
            @NonNull String[] selectedProjectFilter,
            @NonNull SessionCallbacks callbacks,
            @NonNull Runnable onRefresh
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSecondarySheetRoot(
                activity,
                palette,
                "删除项目「" + project.name + "」？",
                "删除项目后，项目内的历史对话会安全移回『未归类』，不会被删除"
        );

        LinearLayout btnRow = createActionButtonsRow(activity);
        MaterialButton btnCancel = createSecondarySheetButton(activity, palette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnConfirm = createDangerFilledSheetButton(activity, "确认删除项目");
        btnConfirm.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            boolean removed = store.deleteProject(appUserId, project.id);
            dialog.dismiss();
            if (removed) {
                if (project.id.equals(selectedProjectFilter[0])) {
                    selectedProjectFilter[0] = null;
                }
                if (!activeSessionId.isEmpty()) {
                    AgentSessionStore.SavedSession updatedActive = store.getSession(appUserId, activeSessionId);
                    if (updatedActive != null) {
                        callbacks.onActiveSessionChanged(updatedActive);
                    }
                }
                onRefresh.run();
                Toast.makeText(activity, "已删除项目，原对话已移回「未归类」", Toast.LENGTH_SHORT).show();
            }
        });
        addDialogButtonsPair(activity, btnRow, btnCancel, btnConfirm);
        root.addView(btnRow);

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static void showAssignProjectSheet(
            @NonNull Activity activity,
            @NonNull AgentSessionStore store,
            @Nullable String appUserId,
            @NonNull AgentSessionStore.SavedSession session,
            boolean isCurrentSession,
            @NonNull SessionCallbacks callbacks,
            @NonNull Runnable onRefresh
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSecondarySheetRoot(
                activity,
                palette,
                "归入巡礼项目",
                "为「" + session.title + "」选择所属项目分类"
        );
        final LinearLayout options = AppThemeStyler.createSheetScrollContainer(activity, root);

        List<AgentSessionStore.AgentProject> projects = store.listProjects(appUserId);
        for (AgentSessionStore.AgentProject proj : projects) {
            boolean selected = proj.id.equals(session.projectId);
            int projColor = parseProjectColor(proj.colorHex, palette.primary);
            View card = createAssignOptionCard(
                    activity,
                    palette,
                    proj.name,
                    selected ? "当前所在项目" : "点击归入此项目",
                    projColor,
                    selected,
                    v -> {
                        UiMotionHelper.confirm(v);
                        store.assignSessionToProject(appUserId, session.sessionId, proj.id);
                        dialog.dismiss();
                        if (isCurrentSession) {
                            AgentSessionStore.SavedSession updated = store.getSession(appUserId, session.sessionId);
                            if (updated != null) {
                                callbacks.onActiveSessionChanged(updated);
                            }
                        }
                        onRefresh.run();
                        Toast.makeText(activity, "已归入项目：「" + proj.name + "」", Toast.LENGTH_SHORT).show();
                    }
            );
            options.addView(card);
        }

        // 移出项目（未归类）
        boolean isUnassigned = session.projectId.isEmpty();
        View unassignedCard = createAssignOptionCard(
                activity,
                palette,
                "移出项目（未归类）",
                isUnassigned ? "当前为未归类状态" : "保留历史对话，仅移除项目归属",
                null,
                isUnassigned,
                v -> {
                    UiMotionHelper.confirm(v);
                    store.assignSessionToProject(appUserId, session.sessionId, "");
                    dialog.dismiss();
                    if (isCurrentSession) {
                        AgentSessionStore.SavedSession updated = store.getSession(appUserId, session.sessionId);
                        if (updated != null) {
                            callbacks.onActiveSessionChanged(updated);
                        }
                    }
                    onRefresh.run();
                    Toast.makeText(activity, "已移回「未归类」", Toast.LENGTH_SHORT).show();
                }
        );
        options.addView(unassignedCard);

        // ＋ 新建项目并归入
        MaterialButton btnNewProjAndAssign = createPrimarySheetButton(activity, palette, "＋ 新建项目并归入");
        LinearLayout.LayoutParams newLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        newLp.topMargin = dp(activity, 8);
        btnNewProjAndAssign.setLayoutParams(newLp);
        btnNewProjAndAssign.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
            showCreateProjectSheet(activity, store, appUserId, true, created -> {
                store.assignSessionToProject(appUserId, session.sessionId, created.id);
                if (isCurrentSession) {
                    AgentSessionStore.SavedSession updated = store.getSession(appUserId, session.sessionId);
                    if (updated != null) {
                        callbacks.onActiveSessionChanged(updated);
                    }
                }
                onRefresh.run();
                Toast.makeText(activity, "已归入新项目：「" + created.name + "」", Toast.LENGTH_SHORT).show();
            });
        });
        root.addView(btnNewProjAndAssign);

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static void showRenameSessionSheet(
            @NonNull Activity activity,
            @NonNull AgentSessionStore store,
            @Nullable String appUserId,
            @NonNull AgentSessionStore.SavedSession session,
            boolean isCurrentSession,
            @NonNull SessionCallbacks callbacks,
            @NonNull Runnable onRefresh
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSecondarySheetRoot(
                activity,
                palette,
                "重命名对话",
                "自定义更好记的巡礼会话标题"
        );

        final EditText etTitle = createStyledInput(
                activity,
                palette,
                "输入对话标题",
                session.title,
                AgentSessionStore.MAX_SESSION_TITLE_LENGTH
        );
        etTitle.setSelection(etTitle.getText().length());
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etLp.bottomMargin = dp(activity, 16);
        root.addView(etTitle, etLp);

        LinearLayout btnRow = createActionButtonsRow(activity);
        MaterialButton btnCancel = createSecondarySheetButton(activity, palette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnSave = createPrimarySheetButton(activity, palette, "保存标题");
        btnSave.setOnClickListener(v -> {
            String newTitle = readTrimmed(etTitle);
            if (newTitle.isEmpty()) {
                UiMotionHelper.shakeError(etTitle);
                Toast.makeText(activity, "请输入对话标题", Toast.LENGTH_SHORT).show();
                return;
            }
            boolean ok = store.renameSession(appUserId, session.sessionId, newTitle);
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            if (ok) {
                if (isCurrentSession) {
                    AgentSessionStore.SavedSession updated = store.getSession(appUserId, session.sessionId);
                    if (updated != null) {
                        callbacks.onActiveSessionChanged(updated);
                    }
                }
                onRefresh.run();
            }
        });
        addDialogButtonsPair(activity, btnRow, btnCancel, btnSave);
        root.addView(btnRow);

        configureSoftInputResize(dialog);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static void showDeleteSessionConfirmSheet(
            @NonNull Activity activity,
            @NonNull AgentSessionStore store,
            @Nullable String appUserId,
            @NonNull AgentSessionStore.SavedSession session,
            boolean isCurrentSession,
            @NonNull SessionCallbacks callbacks,
            @NonNull Runnable onRefresh
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final String subtitle = isCurrentSession
                ? "「" + session.title + "」是当前正在查看的对话，删除后将自动开启空白新对话。"
                : "确定要删除「" + session.title + "」吗？删除后无法恢复。";
        final LinearLayout root = createSecondarySheetRoot(
                activity,
                palette,
                "删除这条历史对话？",
                subtitle
        );

        LinearLayout btnRow = createActionButtonsRow(activity);
        MaterialButton btnCancel = createSecondarySheetButton(activity, palette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnDelete = createDangerFilledSheetButton(activity, "确认删除");
        btnDelete.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            boolean deleted = store.deleteSession(appUserId, session.sessionId);
            dialog.dismiss();
            if (deleted) {
                if (isCurrentSession) {
                    callbacks.onActiveSessionChanged(null);
                }
                onRefresh.run();
                Toast.makeText(activity, "已删除对话", Toast.LENGTH_SHORT).show();
            }
        });
        addDialogButtonsPair(activity, btnRow, btnCancel, btnDelete);
        root.addView(btnRow);

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    // =========================================================================
    // Theme-Aware Visual Building Blocks
    // =========================================================================

    @NonNull
    private static View createDragHandle(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette
    ) {
        View handle = new View(context);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(context, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(context, 42), dp(context, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(context, 14);
        handle.setLayoutParams(hLp);
        return handle;
    }

    @NonNull
    private static LinearLayout createSecondarySheetRoot(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String title,
            @NonNull String subtitle
    ) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 24));
        AppThemeStyler.applyToBottomSheet(context, root);

        root.addView(createDragHandle(context, palette));

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        root.addView(tvTitle);

        TextView tvSub = new TextView(context);
        tvSub.setText(subtitle);
        tvSub.setTextColor(palette.textSecondary);
        tvSub.setTextSize(12.8f);
        tvSub.setLineSpacing(dp(context, 3), 1f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(context, 5);
        subLp.bottomMargin = dp(context, 14);
        root.addView(tvSub, subLp);

        return root;
    }

    @NonNull
    private static View createAssignOptionCard(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            @NonNull String desc,
            @Nullable Integer colorDot,
            boolean selected,
            @NonNull View.OnClickListener onClick
    ) {
        MaterialCardView card = new MaterialCardView(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 8);
        card.setLayoutParams(lp);
        card.setRadius(dp(context, 16));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(selected ? palette.softPrimaryBg : palette.surfaceElevated);
        card.setStrokeColor(selected ? palette.primary : palette.stroke);
        card.setStrokeWidth(dp(context, selected ? 2 : 1));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));

        if (colorDot != null) {
            View dot = createColorDotView(context, colorDot, 12);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(context, 12), dp(context, 12));
            dotLp.setMarginEnd(dp(context, 11));
            row.addView(dot, dotLp);
        }

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView tvLabel = new TextView(context);
        tvLabel.setText(label);
        tvLabel.setTextColor(selected ? palette.primary : palette.textPrimary);
        tvLabel.setTextSize(14.5f);
        tvLabel.setTypeface(null, Typeface.BOLD);
        texts.addView(tvLabel);

        TextView tvDesc = new TextView(context);
        tvDesc.setText(desc);
        tvDesc.setTextColor(palette.textSecondary);
        tvDesc.setTextSize(12f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(context, 2);
        texts.addView(tvDesc, dLp);

        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = createPillBadge(
                context,
                selected ? "✦ 当前" : "选择",
                selected ? Color.WHITE : palette.primary,
                selected ? palette.primary : palette.softPrimaryBg
        );
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.setMarginStart(dp(context, 8));
        row.addView(badge, bLp);

        card.addView(row);
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(onClick);
        return card;
    }

    @NonNull
    private static View createFilterChip(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            @Nullable Integer colorDot,
            boolean selected
    ) {
        LinearLayout chip = new LinearLayout(context);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setMinimumHeight(dp(context, 32));
        chip.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));

        int activeFill = colorDot != null ? colorDot : palette.primary;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 999));
        bg.setColor(selected ? activeFill : palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(context, 1)), selected ? activeFill : palette.stroke);
        chip.setBackground(bg);

        if (colorDot != null) {
            View dot = createColorDotView(context, selected ? Color.WHITE : colorDot, 8);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(context, 8), dp(context, 8));
            dotLp.setMarginEnd(dp(context, 6));
            chip.addView(dot, dotLp);
        }

        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(selected ? Color.WHITE : palette.textPrimary);
        tv.setTextSize(12.2f);
        tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setSingleLine(true);
        chip.addView(tv);

        UiMotionHelper.attachSpringPress(chip);
        return chip;
    }

    @NonNull
    private static View createColorDotView(@NonNull Context context, int color, int sizeDp) {
        View dot = new View(context);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        dot.setBackground(bg);
        dot.setLayoutParams(new ViewGroup.LayoutParams(dp(context, sizeDp), dp(context, sizeDp)));
        return dot;
    }

    private static void addChipWithSpacing(
            @NonNull Context context,
            @NonNull LinearLayout row,
            @NonNull View chip
    ) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(context, 8));
        row.addView(chip, lp);
    }

    private static void addBadgeWithSpacing(
            @NonNull Context context,
            @NonNull LinearLayout row,
            @NonNull View badge
    ) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(context, 6));
        row.addView(badge, lp);
    }

    private static void addActionPillWithGap(
            @NonNull Context context,
            @NonNull LinearLayout row,
            @NonNull View pill
    ) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(context, 6));
        row.addView(pill, lp);
    }

    private static void addWeightedAction(
            @NonNull Context context,
            @NonNull LinearLayout row,
            @NonNull View pill,
            boolean addEndGap
    ) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (addEndGap) {
            lp.setMarginEnd(dp(context, 6));
        }
        row.addView(pill, lp);
    }

    @NonNull
    private static TextView createPillBadge(
            @NonNull Context context,
            @NonNull String text,
            int textColor,
            int bgColor
    ) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setTextSize(11f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setMaxWidth(dp(context, 150));
        tv.setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 999));
        bg.setColor(bgColor);
        tv.setBackground(bg);
        return tv;
    }

    @NonNull
    private static TextView createInlineActionPill(
            @NonNull Context context,
            @NonNull String label,
            int textColor,
            int bgColor,
            int strokeColor
    ) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setMinimumHeight(dp(context, 30));
        tv.setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 10));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(context, 1)), strokeColor);
        tv.setBackground(bg);
        UiMotionHelper.attachSpringPress(tv);
        return tv;
    }

    @NonNull
    private static MaterialButton createHeaderCompactButton(
            @NonNull Context context,
            @NonNull String label,
            int textColor,
            int bgColor,
            int strokeColor
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(11.8f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setSingleLine(true);
        btn.setCornerRadius(dp(context, 999));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight(dp(context, 32));
        btn.setMinimumHeight(dp(context, 32));
        btn.setPadding(dp(context, 11), dp(context, 4), dp(context, 11), dp(context, 4));
        btn.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        btn.setTextColor(textColor);
        btn.setStrokeWidth(Math.max(1, dp(context, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(strokeColor));
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static TextView createFieldLabel(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String text
    ) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(palette.textSecondary);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    @NonNull
    private static EditText createStyledInput(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String hint,
            @Nullable String initialValue,
            int maxLength
    ) {
        EditText et = new EditText(context);
        et.setHint(hint);
        et.setText(initialValue == null ? "" : initialValue);
        et.setTextColor(palette.textPrimary);
        et.setHintTextColor(palette.textSecondary);
        et.setTextSize(14.5f);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        if (maxLength > 0) {
            et.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maxLength)});
        }
        et.setPadding(dp(context, 13), dp(context, 11), dp(context, 13), dp(context, 11));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(context, 12));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        et.setBackground(bg);
        return et;
    }

    @NonNull
    private static LinearLayout createActionButtonsRow(@NonNull Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private static void addDialogButtonsPair(
            @NonNull Context context,
            @NonNull LinearLayout row,
            @NonNull MaterialButton leftBtn,
            @NonNull MaterialButton rightBtn
    ) {
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftLp.setMarginEnd(dp(context, 10));
        row.addView(leftBtn, leftLp);
        row.addView(rightBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    @NonNull
    private static MaterialButton createPrimarySheetButton(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(context, 44));
        btn.setBackgroundTintList(ColorStateList.valueOf(palette.primary));
        btn.setTextColor(Color.WHITE);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static MaterialButton createSecondarySheetButton(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(context, 44));
        btn.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btn.setTextColor(palette.textSecondary);
        btn.setStrokeWidth(Math.max(1, dp(context, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static MaterialButton createDangerSheetButton(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(context, 44));
        btn.setBackgroundTintList(ColorStateList.valueOf(dangerBgColor(palette)));
        btn.setTextColor(dangerTextColor(palette));
        btn.setStrokeWidth(Math.max(1, dp(context, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(dangerStrokeColor(palette)));
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static MaterialButton createDangerFilledSheetButton(
            @NonNull Context context,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(context, 44));
        btn.setBackgroundTintList(ColorStateList.valueOf(0xFFDC2626));
        btn.setTextColor(Color.WHITE);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    private static int countConversationTurns(@NonNull AgentSessionStore.SavedSession session) {
        int userTurns = 0;
        for (TourAgentModels.AgentChatMessage msg : session.messages) {
            if (msg != null && msg.fromUser) {
                userTurns++;
            }
        }
        int foldedApprox = session.foldedTurnCount > 0 ? Math.max(1, (session.foldedTurnCount + 1) / 2) : 0;
        int total = userTurns + foldedApprox;
        if (total <= 0 && !session.messages.isEmpty()) {
            return 1;
        }
        return total;
    }

    private static int parseProjectColor(@Nullable String colorHex, int fallback) {
        if (colorHex == null || colorHex.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Color.parseColor(colorHex.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static int lightenForDarkMode(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        return Color.rgb(
                Math.min(255, r + (255 - r) * 38 / 100),
                Math.min(255, g + (255 - g) * 38 / 100),
                Math.min(255, b + (255 - b) * 38 / 100)
        );
    }

    private static int amberBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF2D2414 : 0xFFFFFBEB;
    }

    private static int amberStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFB45309 : 0xFFFCD34D;
    }

    private static int amberTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFFCD34D : 0xFFB45309;
    }

    private static int dangerBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF331B1E : 0xFFFEF2F2;
    }

    private static int dangerStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF991B1B : 0xFFFECACA;
    }

    private static int dangerTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFF87171 : 0xFFDC2626;
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static void configureSoftInputResize(@NonNull BottomSheetDialog dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    @NonNull
    private static String readTrimmed(@NonNull EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private static boolean isActivityUnavailable(@Nullable Activity activity) {
        return activity == null || activity.isFinishing() || activity.isDestroyed();
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
