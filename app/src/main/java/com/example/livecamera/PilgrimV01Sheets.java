package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

/**
 * Public facade for Theme-aware Material 3 BottomSheetDialog flows of Pilgrimage Assistant v0.1 & Sites integration:
 * 1. Work candidate selection & manual correction ({@link PilgrimWorkCandidateSheet})
 * 2. Layered guide sheet + opt-in detailed analysis ({@link PilgrimLayeredGuideSheet})
 * 3. Cloud-synced route drafts, 409 conflict compare, cross-work merge & route preview ({@link PilgrimRouteDraftSheet})
 * 4. Formal travel plan prepare & confirm + reorder diff + target plan picker ({@link PilgrimActionConfirmSheet})
 * 5. Opt-in "行程中" active risk alerts ({@link PilgrimInTripAlertsSheet})
 */
public final class PilgrimV01Sheets {

    public static final String TAG_CANDIDATE_VERIFIED_SECTION = "pilgrim_verified_candidates_section";
    public static final String TAG_CANDIDATE_UNVERIFIED_TOGGLE = "pilgrim_unverified_candidates_toggle";
    public static final String TAG_CANDIDATE_REMEMBER_CHECKBOX = "pilgrim_remember_correction_checkbox";
    public static final String TAG_GUIDE_EXPLAIN_DETAIL_BUTTON = "pilgrim_explain_detail_button";
    public static final String TAG_GUIDE_SCENE_EVIDENCE_CARD = "pilgrim_scene_evidence_card";
    public static final String TAG_DRAFT_SYNC_CLOUD_BUTTON = "pilgrim_draft_sync_cloud_button";
    public static final String TAG_DRAFT_CONFLICT_USE_CLOUD = "pilgrim_draft_conflict_use_cloud";
    public static final String TAG_DRAFT_CONFLICT_OVERWRITE = "pilgrim_draft_conflict_overwrite";
    public static final String TAG_PREVIEW_CURRENT_LOCATION_OPT_IN = "pilgrim_preview_current_location_checkbox";
    public static final String TAG_PREVIEW_RUN_BUTTON = "pilgrim_preview_run_button";
    public static final String TAG_PREVIEW_RESULT_CONTAINER = "pilgrim_preview_result_container";
    public static final String TAG_PREVIEW_DROP_ACCEPT_BUTTON = "pilgrim_preview_drop_accept_button";
    public static final String TAG_PREVIEW_DROP_KEEP_BUTTON = "pilgrim_preview_drop_keep_button";
    public static final String TAG_PREPARE_SWITCH_PLAN_BUTTON = "pilgrim_prepare_switch_plan_button";
    public static final String TAG_PREPARE_CONFIRM_BUTTON = "pilgrim_prepare_confirm_button";
    public static final String TAG_PREPARE_REORDER_DIFF_CARD = "pilgrim_prepare_reorder_diff_card";

    private PilgrimV01Sheets() {
    }

    public interface WorkSelectionCallback {
        void onSelectionApplied(
                @NonNull String workName,
                int subjectId,
                @NonNull String spotName,
                boolean spotConfirmed,
                boolean saveLongTermMemory
        );

        default void onSelectionApplied(
                @NonNull String workName,
                int subjectId,
                @NonNull String spotName,
                @NonNull String pointId,
                boolean spotConfirmed,
                boolean saveLongTermMemory
        ) {
            onSelectionApplied(workName, subjectId, spotName, spotConfirmed, saveLongTermMemory);
        }
    }

    public interface GuideActionCallback {
        void onConfirmSpotRequested();

        void onNavigateSpotRequested();

        void onAskDetailedInChat(@NonNull String prompt);

        default void onDetailedAnalysisLoaded(@NonNull TourAgentModels.AgentTurnResult turnResult) {
        }
    }

    public interface RouteDraftCallback {
        void onDraftUpdated(@NonNull PilgrimAssistantStore.WorkRouteDraft updated);

        void onRequestConfirmSaveToPlan(@NonNull PilgrimAssistantStore.WorkRouteDraft draft);

        default void onRequestReorderExistingPlan(int planId, @NonNull String planTitle) {
        }
    }

    public interface InTripCallback {
        void onInTripToggled(boolean enabled);

        void onApplySkipStopAndReplan(@NonNull PilgrimAssistantStore.WorkRouteDraft updatedDraft);
    }

    public interface ActionConfirmedCallback {
        void onConfirmed(@NonNull TourAgentModels.AgentActionConfirmResult confirmResult);
    }

    public interface TargetPlanPickedListener {
        void onPlanPicked(int planId, @NonNull String planTitle);
    }

    interface DraftConsumer {
        void accept(@NonNull PilgrimAssistantStore.WorkRouteDraft draft);
    }

    // =========================================================================
    // 1. Work Candidate Selection & Manual Correction Sheet
    // =========================================================================

    public static void showWorkCandidateAndCorrectionSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            @Nullable List<PilgrimAssistantStore.WorkCandidate> candidates,
            @Nullable PilgrimAssistantStore.CorrectionMemory existingMemory,
            @NonNull WorkSelectionCallback callback
    ) {
        PilgrimWorkCandidateSheet.showWorkCandidateAndCorrectionSheet(
                activity, contextSnapshot, candidates, existingMemory, callback);
    }

    // =========================================================================
    // 2. Layered Guide Sheet + Opt-In Detailed Analysis ("explain_detail" + SceneEvidence)
    // =========================================================================

    public static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @NonNull GuideActionCallback callback
    ) {
        PilgrimLayeredGuideSheet.showLayeredGuideSheet(
                activity, contextSnapshot, spotConfirmed, verifiedEpisodeCitation, callback);
    }

    public static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable String appUserId,
            @Nullable String sessionId,
            @Nullable List<TourAgentModels.AgentChatMessage> history,
            @NonNull GuideActionCallback callback
    ) {
        PilgrimLayeredGuideSheet.showLayeredGuideSheet(
                activity, contextSnapshot, spotConfirmed, verifiedEpisodeCitation,
                apiClient, authCred, appUserId, sessionId, history, callback);
    }

    public static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable String appUserId,
            @Nullable String sessionId,
            @Nullable List<TourAgentModels.AgentChatMessage> history,
            @Nullable AgentModelSettings.ResolvedEndpoint fallbackDirectEndpoint,
            @NonNull GuideActionCallback callback
    ) {
        PilgrimLayeredGuideSheet.showLayeredGuideSheet(
                activity, contextSnapshot, spotConfirmed, verifiedEpisodeCitation,
                apiClient, authCred, appUserId, sessionId, history, fallbackDirectEndpoint, callback);
    }

    /**
     * Reusable SceneEvidence verification view used both in Layered Guide Sheet and AgentAssistantController chat feed.
     */
    @NonNull
    public static View createSceneEvidenceBlockView(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @Nullable TourAgentModels.SceneEvidence evidence,
            @Nullable TourAgentModels.AgentContextSnapshot ctx,
            boolean spotConfirmed
    ) {
        return PilgrimLayeredGuideSheet.createSceneEvidenceBlockView(
                activity, palette, evidence, ctx, spotConfirmed);
    }

    // =========================================================================
    // 3. Cloud Drafts, 409 Conflict Compare, Cross-Work Merge & Route Preview Sheet
    // =========================================================================

    public static void showRouteDraftAndMergeSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @Nullable List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            @NonNull RouteDraftCallback callback
    ) {
        PilgrimRouteDraftSheet.showRouteDraftAndMergeSheet(
                activity, store, appUserId, currentDraft, allDrafts, callback);
    }

    public static void showRouteDraftAndMergeSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @Nullable List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @NonNull RouteDraftCallback callback
    ) {
        PilgrimRouteDraftSheet.showRouteDraftAndMergeSheet(
                activity, store, appUserId, currentDraft, allDrafts,
                contextSnapshot, apiClient, authCred, callback);
    }

    public static void showDraftConflictComparisonDialog(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull TourAgentApiClient apiClient,
            @NonNull String authCred,
            @NonNull PilgrimAssistantStore.WorkRouteDraft localDraft,
            @NonNull TourAgentModels.CloudDraft latestCloud,
            @NonNull TourAgentModels.AgentContextSnapshot ctx,
            @NonNull DraftConsumer onResolved
    ) {
        PilgrimRouteDraftSheet.showDraftConflictComparisonDialog(
                activity, palette, apiClient, authCred, localDraft, latestCloud, ctx, onResolved);
    }

    // =========================================================================
    // 4. Formal Travel Plan Prepare & Confirm + Reorder Diff Sheet
    // =========================================================================

    /**
     * Reusable Reorder Diff view rendering clear 调整前 (previousOrder) → 调整后 (proposedOrder) lists.
     */
    @NonNull
    public static View createReorderDiffCardView(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull List<TourAgentModels.OrderedStopRef> previousOrder,
            @NonNull List<TourAgentModels.OrderedStopRef> proposedOrder
    ) {
        return PilgrimActionConfirmSheet.createReorderDiffCardView(
                context, palette, previousOrder, proposedOrder);
    }

    /**
     * Opens a formal travel plan prepare & confirm sheet supporting:
     * - New travel plan creation (target_plan_id = 0, plan_name + destination_name)
     * - Appending/merging into existing travel plan (target_plan_id > 0)
     * - Cloud draft source (draft_id + draft_revision) OR stop items source
     * - Automatic re-prepare whenever target plan changes or 409 conflict occurs
     * - Graceful fallback to legacy confirmAction when unswitched legacy server returns 404 on /actions/prepare
     */
    public static void showActionPrepareConfirmSheet(
            @NonNull AppCompatActivity activity,
            @NonNull TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable PilgrimAssistantStore.WorkRouteDraft sourceDraft,
            @NonNull List<TourAgentModels.AgentStopItem> fallbackItems,
            int initialTargetPlanId,
            @Nullable String initialTargetPlanName,
            @Nullable String defaultDestinationName,
            @NonNull ActionConfirmedCallback callback
    ) {
        PilgrimActionConfirmSheet.showActionPrepareConfirmSheet(
                activity, apiClient, authCred, sourceDraft, fallbackItems,
                initialTargetPlanId, initialTargetPlanName, defaultDestinationName, callback);
    }

    /**
     * Opens a sheet to reorder stops of an existing formal Travel Plan via
     * action_type:"travel_plan_reorder_stops", showing 调整前 (previousOrder) → 调整后 (proposedOrder)
     * before confirming via /actions/{proposal_id}/confirm.
     */
    public static void showPlanReorderPrepareSheet(
            @NonNull AppCompatActivity activity,
            @NonNull TourAgentApiClient apiClient,
            @Nullable String authCred,
            int targetPlanId,
            @Nullable String targetPlanTitle,
            @NonNull ActionConfirmedCallback callback
    ) {
        PilgrimActionConfirmSheet.showPlanReorderPrepareSheet(
                activity, apiClient, authCred, targetPlanId, targetPlanTitle, callback);
    }

    public static void pickTargetTravelPlanIncludingCreateNew(
            @NonNull AppCompatActivity activity,
            @NonNull String authCred,
            int currentPlanId,
            @NonNull TargetPlanPickedListener listener
    ) {
        PilgrimActionConfirmSheet.pickTargetTravelPlanIncludingCreateNew(
                activity, authCred, currentPlanId, listener);
    }

    // =========================================================================
    // 5. Opt-in "行程中" Active Risk Alerts Sheet (§2.4)
    // =========================================================================

    public static void showInTripAlertsSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @NonNull InTripCallback callback
    ) {
        PilgrimInTripAlertsSheet.showInTripAlertsSheet(
                activity, store, appUserId, currentDraft, callback);
    }
}
