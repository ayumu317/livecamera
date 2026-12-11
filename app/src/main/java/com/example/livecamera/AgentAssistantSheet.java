package com.example.livecamera;

import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

/**
 * 75%-height contextual Liquid-Glass BottomSheet for the pilgrimage navigator Agent.
 * Launched from recognition results, travel plans, or diary without leaving the current screen.
 */
public final class AgentAssistantSheet {

    private AgentAssistantSheet() {
    }

    @Nullable
    public static BottomSheetDialog show(
            @NonNull AppCompatActivity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View root = LayoutInflater.from(activity).inflate(R.layout.dialog_agent_assistant_sheet, null, false);

        // Size sheet body to ~68% of screen height so the full sheet settles comfortably near 75%
        int screenHeight = activity.getResources().getDisplayMetrics().heightPixels;
        FrameLayout bodyWrap = root.findViewById(R.id.layoutAgentSheetBody);
        if (bodyWrap != null && screenHeight > 0) {
            ViewGroup.LayoutParams lp = bodyWrap.getLayoutParams();
            lp.height = Math.max(Math.round(380 * activity.getResources().getDisplayMetrics().density),
                    (int) (screenHeight * 0.64f));
            bodyWrap.setLayoutParams(lp);
        }

        AppThemeStyler.applyToBottomSheet(activity, root);

        TextView tvBadge = root.findViewById(R.id.tvAgentSheetBadge);
        MaterialButton btnSettings = root.findViewById(R.id.btnAgentSheetSettings);
        MaterialButton btnExpand = root.findViewById(R.id.btnAgentSheetExpand);

        final AgentAssistantController controller = new AgentAssistantController(
                activity,
                root,
                contextSnapshot,
                new AgentAssistantController.HostCallbacks() {
                    @Override
                    public void onPendingCountChanged(int pendingProposals) {
                        if (tvBadge == null) return;
                        if (pendingProposals > 0) {
                            tvBadge.setVisibility(View.VISIBLE);
                            tvBadge.setText(pendingProposals + " 项待确认");
                        } else {
                            tvBadge.setVisibility(View.GONE);
                        }
                    }

                    @Override
                    public void onOpenTravelPlans() {
                        dialog.dismiss();
                        if (!(activity instanceof TravelPlanActivity)) {
                            activity.startActivity(new Intent(activity, TravelPlanActivity.class));
                        }
                    }

                    @Override
                    public void onRequestClose() {
                        dialog.dismiss();
                    }
                }
        );

        if (btnSettings != null) {
            UiMotionHelper.attachSpringPress(btnSettings);
            btnSettings.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                activity.startActivity(new Intent(activity, AgentSettingsActivity.class));
            });
        }
        if (btnExpand != null) {
            UiMotionHelper.attachSpringPress(btnExpand);
            btnExpand.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                TourAgentModels.AgentContextSnapshot ctx = controller.getCurrentContext();
                dialog.dismiss();
                AgentAssistantActivity.launch(activity, ctx);
            });
        }

        final ViewTreeObserver.OnWindowFocusChangeListener windowFocusListener = hasFocus -> {
            if (hasFocus && dialog.isShowing() && !activity.isFinishing() && !activity.isDestroyed()) {
                controller.refreshModelControls();
            }
        };
        root.getViewTreeObserver().addOnWindowFocusChangeListener(windowFocusListener);

        dialog.setOnDismissListener(d -> {
            ViewTreeObserver vto = root.getViewTreeObserver();
            if (vto.isAlive()) {
                vto.removeOnWindowFocusChangeListener(windowFocusListener);
            }
            controller.destroy();
        });
        AppThemeStyler.presentBottomSheet(dialog, root);
        return dialog;
    }
}
