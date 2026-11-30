package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Real-time context window estimator and rolling conversation compactor for the Pilgrimage Agent.
 * Computes live context occupancy (system + APP telemetry + compressed memory + history + draft input)
 * and supports both LLM-assisted and deterministic offline fallback compaction.
 */
public final class AgentContextCompactor {

    public static final int DEFAULT_KEEP_RECENT_TURNS = 4;
    private static final int MAX_LOCAL_SUMMARY_CHARS = 1400;

    private AgentContextCompactor() {
    }

    public static final class ContextUsageSnapshot {
        public final int systemAndAppTokens;
        public final int compressedMemoryTokens;
        public final int historyTokens;
        public final int draftInputTokens;
        public final int totalUsedTokens;
        public final int contextWindowTokens;
        public final int usagePercent;
        public final int activeTurnCount;
        public final int foldedTurnCount;
        public final int compressionCount;

        public ContextUsageSnapshot(
                int systemAndAppTokens,
                int compressedMemoryTokens,
                int historyTokens,
                int draftInputTokens,
                int contextWindowTokens,
                int activeTurnCount,
                int foldedTurnCount,
                int compressionCount
        ) {
            this.systemAndAppTokens = Math.max(0, systemAndAppTokens);
            this.compressedMemoryTokens = Math.max(0, compressedMemoryTokens);
            this.historyTokens = Math.max(0, historyTokens);
            this.draftInputTokens = Math.max(0, draftInputTokens);
            this.totalUsedTokens = this.systemAndAppTokens
                    + this.compressedMemoryTokens
                    + this.historyTokens
                    + this.draftInputTokens;
            this.contextWindowTokens = Math.max(AgentModelSettings.MIN_CONTEXT_WINDOW_TOKENS, contextWindowTokens);
            int pct = (int) Math.round((this.totalUsedTokens * 100.0) / this.contextWindowTokens);
            this.usagePercent = Math.max(0, Math.min(100, pct));
            this.activeTurnCount = Math.max(0, activeTurnCount);
            this.foldedTurnCount = Math.max(0, foldedTurnCount);
            this.compressionCount = Math.max(0, compressionCount);
        }

        public boolean shouldAutoCompact(int thresholdPercent) {
            int clamped = Math.max(50, Math.min(95, thresholdPercent));
            return usagePercent >= clamped && activeTurnCount >= 4;
        }

        @NonNull
        public String buildInlineLabel() {
            return "上下文 " + formatTokenCount(totalUsedTokens)
                    + " / " + formatTokenCount(contextWindowTokens)
                    + " (" + usagePercent + "%)";
        }
    }

    public static final class CompactionSplit {
        @NonNull public final List<TourAgentModels.AgentChatMessage> turnsToFold;
        @NonNull public final List<TourAgentModels.AgentChatMessage> turnsToKeep;

        public CompactionSplit(
                @NonNull List<TourAgentModels.AgentChatMessage> turnsToFold,
                @NonNull List<TourAgentModels.AgentChatMessage> turnsToKeep
        ) {
            this.turnsToFold = Collections.unmodifiableList(new ArrayList<>(turnsToFold));
            this.turnsToKeep = Collections.unmodifiableList(new ArrayList<>(turnsToKeep));
        }

        public boolean canCompact() {
            return !turnsToFold.isEmpty();
        }
    }

    public static final class CompactionOutcome {
        @NonNull public final String newSummary;
        @NonNull public final List<TourAgentModels.AgentChatMessage> keptTurns;
        public final int foldedTurnCount;
        public final int tokensBefore;
        public final int tokensAfter;
        public final boolean usedLlm;

        public CompactionOutcome(
                @NonNull String newSummary,
                @NonNull List<TourAgentModels.AgentChatMessage> keptTurns,
                int foldedTurnCount,
                int tokensBefore,
                int tokensAfter,
                boolean usedLlm
        ) {
            this.newSummary = newSummary;
            this.keptTurns = Collections.unmodifiableList(new ArrayList<>(keptTurns));
            this.foldedTurnCount = Math.max(0, foldedTurnCount);
            this.tokensBefore = Math.max(0, tokensBefore);
            this.tokensAfter = Math.max(0, tokensAfter);
            this.usedLlm = usedLlm;
        }

        public int savedTokens() {
            return Math.max(0, tokensBefore - tokensAfter);
        }
    }

    @NonNull
    public static ContextUsageSnapshot measure(
            @Nullable String systemAndAppPrompt,
            @Nullable String compressedSummary,
            @NonNull List<TourAgentModels.AgentChatMessage> activeMessages,
            @Nullable String draftInput,
            int contextWindowTokens,
            int foldedTurnCount,
            int compressionCount
    ) {
        int sysTokens = OpenCodeDirectClient.estimateTokens(systemAndAppPrompt);
        int memTokens = OpenCodeDirectClient.estimateTokens(compressedSummary);
        int histTokens = 0;
        for (TourAgentModels.AgentChatMessage msg : activeMessages) {
            if (msg == null || msg.text.isEmpty()) continue;
            histTokens += OpenCodeDirectClient.estimateTokens(msg.text) + 12;
        }
        int draftTokens = OpenCodeDirectClient.estimateTokens(draftInput);
        return new ContextUsageSnapshot(
                sysTokens,
                memTokens,
                histTokens,
                draftTokens,
                contextWindowTokens,
                activeMessages.size(),
                foldedTurnCount,
                compressionCount
        );
    }

    @NonNull
    public static CompactionSplit planSplit(
            @NonNull List<TourAgentModels.AgentChatMessage> activeMessages,
            boolean manualTrigger
    ) {
        int total = activeMessages.size();
        if (total < 2) {
            return new CompactionSplit(Collections.emptyList(), activeMessages);
        }
        int keepCount;
        if (manualTrigger) {
            keepCount = total <= 3 ? 1 : Math.min(2, total - 1);
        } else {
            keepCount = total <= DEFAULT_KEEP_RECENT_TURNS ? Math.max(1, total / 2) : DEFAULT_KEEP_RECENT_TURNS;
        }
        int splitIndex = Math.max(0, total - keepCount);
        if (splitIndex <= 0) {
            return new CompactionSplit(Collections.emptyList(), activeMessages);
        }
        return new CompactionSplit(
                activeMessages.subList(0, splitIndex),
                activeMessages.subList(splitIndex, total)
        );
    }

    @NonNull
    public static String buildLlmCompactionSystemPrompt() {
        return "你是对话上下文压缩引擎。请将历史巡礼对话与已有记忆压缩成一份极简、高信息密度的中文工作记忆（不超过 350 字）。\n"
                + "必须保留：\n"
                + "1. 用户提及的作品名、机位地点、坐标、目标行程计划 ID 或名称；\n"
                + "2. 用户偏好（步行时长、主题/识图偏好、拍照时间偏好等）；\n"
                + "3. 已完成的 APP 查询或接管操作，以及尚未完成的后续意图。\n"
                + "直接输出结构化要点，不要寒暄，不要编造未出现过的信息。";
    }

    @NonNull
    public static String buildLlmCompactionUserPrompt(
            @Nullable String existingSummary,
            @NonNull List<TourAgentModels.AgentChatMessage> turnsToFold,
            @Nullable TourAgentModels.AgentContextSnapshot ctx
    ) {
        StringBuilder sb = new StringBuilder();
        if (ctx != null && ctx.hasVisibleContext()) {
            sb.append("当前绑定上下文：").append(ctx.buildContextLabel()).append("\n");
        }
        if (existingSummary != null && !existingSummary.trim().isEmpty()) {
            sb.append("【已有压缩记忆】\n").append(existingSummary.trim()).append("\n\n");
        }
        sb.append("【需要折叠的较早对话】\n");
        for (int i = 0; i < turnsToFold.size(); i++) {
            TourAgentModels.AgentChatMessage m = turnsToFold.get(i);
            if (m == null || m.text.isEmpty()) continue;
            String snippet = m.text.length() > 500 ? m.text.substring(0, 500) + "…" : m.text;
            sb.append(m.fromUser ? "用户：" : "助手：").append(snippet).append("\n");
        }
        sb.append("\n请合并上述内容，输出更新后的紧凑记忆摘要：");
        return sb.toString();
    }

    @NonNull
    public static String buildDeterministicSummary(
            @Nullable String existingSummary,
            @NonNull List<TourAgentModels.AgentChatMessage> turnsToFold,
            @Nullable TourAgentModels.AgentContextSnapshot ctx
    ) {
        StringBuilder sb = new StringBuilder();
        if (ctx != null && ctx.hasVisibleContext()) {
            sb.append("• 绑定上下文：").append(ctx.buildContextLabel()).append("\n");
        }
        if (existingSummary != null && !existingSummary.trim().isEmpty()) {
            String prev = existingSummary.trim();
            if (prev.length() > 480) {
                prev = prev.substring(prev.length() - 480);
            }
            sb.append(prev).append("\n");
        }
        for (TourAgentModels.AgentChatMessage turn : turnsToFold) {
            if (turn == null || turn.text.isEmpty()) continue;
            String clean = turn.text.replace('\n', ' ').replaceAll("\\s+", " ").trim();
            if (clean.length() > 96) clean = clean.substring(0, 95) + "…";
            sb.append(turn.fromUser ? "• 问：" : "• 答：").append(clean).append("\n");
        }
        String merged = sb.toString().trim();
        if (merged.length() > MAX_LOCAL_SUMMARY_CHARS) {
            merged = "…" + merged.substring(merged.length() - (MAX_LOCAL_SUMMARY_CHARS - 1));
        }
        return merged;
    }

    @NonNull
    public static String formatTokenCount(int tokens) {
        int safe = Math.max(0, tokens);
        if (safe >= 1_000_000) {
            if (safe % 1_000_000 == 0) return (safe / 1_000_000) + "M";
            return String.format(Locale.US, "%.1fM", safe / 1_000_000.0);
        }
        if (safe >= 10_000) {
            return Math.round(safe / 1000.0) + "K";
        }
        if (safe >= 1_000) {
            return String.format(Locale.US, "%.1fK", safe / 1000.0);
        }
        return String.valueOf(safe);
    }
}
