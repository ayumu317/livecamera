package com.example.livecamera;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.speech.RecognizerIntent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-permission system Speech-to-Text helper powered by Android {@link RecognizerIntent}.
 */
public final class PilgrimVoiceInputHelper {

    public static final String DEFAULT_LANGUAGE = "zh-CN";
    public static final int DEFAULT_MAX_RESULTS = 3;
    public static final String DEFAULT_PROMPT = "请说出想查询的圣地、作品或行程需求";

    private PilgrimVoiceInputHelper() {
    }

    /**
     * Builds a system speech recognition {@link Intent} using {@link RecognizerIntent#ACTION_RECOGNIZE_SPEECH}.
     */
    @NonNull
    public static Intent createDictationIntent(@Nullable String promptHint) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        );
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, DEFAULT_LANGUAGE);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, DEFAULT_MAX_RESULTS);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, resolvePromptHint(promptHint));
        return intent;
    }

    @NonNull
    static String resolvePromptHint(@Nullable String promptHint) {
        if (promptHint == null) {
            return DEFAULT_PROMPT;
        }
        String trimmed = promptHint.trim();
        return trimmed.isEmpty() ? DEFAULT_PROMPT : trimmed;
    }

    /**
     * Checks whether the current device exposes an Activity able to handle speech dictation.
     */
    public static boolean isVoiceInputAvailable(@NonNull Context context) {
        if (context == null) {
            return false;
        }
        PackageManager packageManager = context.getPackageManager();
        if (packageManager == null) {
            return false;
        }
        try {
            return createDictationIntent(null).resolveActivity(packageManager) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Extracts the first non-blank trimmed recognition candidate from {@link RecognizerIntent#EXTRA_RESULTS}.
     */
    @Nullable
    public static String extractBestTranscript(@Nullable Intent data) {
        if (data == null) {
            return null;
        }
        ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        return selectBestTranscript(results);
    }

    @Nullable
    static String selectBestTranscript(@Nullable List<String> results) {
        if (results == null || results.isEmpty()) {
            return null;
        }
        for (String candidate : results) {
            if (candidate == null) {
                continue;
            }
            String trimmed = candidate.trim();
            if (!trimmed.isEmpty()) {
                return trimmed;
            }
        }
        return null;
    }

    /**
     * Merges a newly dictated transcript into an existing text draft cleanly.
     * Returns trimmed transcript when draft is blank, preserves draft when transcript is blank,
     * omits spaces after CJK punctuation or before punctuation, and inserts a single space at
     * ASCII word boundaries and between distinct unpunctuated phrases.
     */
    @NonNull
    public static String mergeTranscriptWithDraft(
            @Nullable String existingDraft,
            @Nullable String transcript
    ) {
        String cleanTranscript = transcript == null ? "" : transcript.trim();
        if (existingDraft == null || existingDraft.trim().isEmpty()) {
            return cleanTranscript;
        }
        if (cleanTranscript.isEmpty()) {
            return existingDraft;
        }

        String trimmedDraft = trimTrailingWhitespace(existingDraft);
        if (trimmedDraft.isEmpty()) {
            return cleanTranscript;
        }

        char lastDraftChar = trimmedDraft.charAt(trimmedDraft.length() - 1);
        char firstTranscriptChar = cleanTranscript.charAt(0);

        if (isCjkPunctuation(lastDraftChar)
                || isOpeningBracket(lastDraftChar)
                || isClosingOrPausePunctuation(firstTranscriptChar)) {
            return trimmedDraft + cleanTranscript;
        }
        return trimmedDraft + " " + cleanTranscript;
    }

    @NonNull
    private static String trimTrailingWhitespace(@NonNull String value) {
        int end = value.length();
        while (end > 0 && Character.isWhitespace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    private static boolean isCjkPunctuation(char ch) {
        return (ch >= '\u3000' && ch <= '\u303F')
                || (ch >= '\uFF01' && ch <= '\uFF0F')
                || (ch >= '\uFF1A' && ch <= '\uFF20')
                || (ch >= '\uFF3B' && ch <= '\uFF40')
                || (ch >= '\uFF5B' && ch <= '\uFF65')
                || ch == '—'
                || ch == '…'
                || ch == '·'
                || ch == '“'
                || ch == '”'
                || ch == '‘'
                || ch == '’';
    }

    private static boolean isOpeningBracket(char ch) {
        return ch == '(' || ch == '[' || ch == '{' || ch == '（' || ch == '【' || ch == '「' || ch == '『' || ch == '《';
    }

    private static boolean isClosingOrPausePunctuation(char ch) {
        return ch == ',' || ch == '.' || ch == '!' || ch == '?' || ch == ';' || ch == ':'
                || ch == ')' || ch == ']' || ch == '}'
                || ch == '，' || ch == '。' || ch == '！' || ch == '？' || ch == '；' || ch == '：'
                || ch == '、' || ch == '）' || ch == '】' || ch == '」' || ch == '』' || ch == '》';
    }
}
