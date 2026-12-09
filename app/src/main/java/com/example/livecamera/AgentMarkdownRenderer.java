package com.example.livecamera;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.QuoteSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight, zero-dependency Markdown renderer tailored for Pilgrimage Navigator replies.
 * Uses linear single-pass scanning (no backtracking regexes) so it is safe and fast during streaming.
 */
public final class AgentMarkdownRenderer {

    private AgentMarkdownRenderer() {
    }

    static final class ParsedBlock {
        static final int TYPE_PARAGRAPH = 0;
        static final int TYPE_HEADING_1 = 1;
        static final int TYPE_HEADING_2 = 2;
        static final int TYPE_HEADING_3 = 3;
        static final int TYPE_BULLET = 4;
        static final int TYPE_ORDERED = 5;
        static final int TYPE_QUOTE = 6;
        static final int TYPE_DIVIDER = 7;
        static final int TYPE_CODE = 8;

        final int type;
        @NonNull final String prefix;
        @NonNull final String text;

        ParsedBlock(int type, @NonNull String prefix, @NonNull String text) {
            this.type = type;
            this.prefix = prefix;
            this.text = text;
        }
    }

    public static final class MarkdownSegment {
        public static final int KIND_TEXT = 0;
        public static final int KIND_CODE_BLOCK = 1;

        public final int kind;
        @NonNull public final String language;
        @NonNull public final String content;

        public MarkdownSegment(int kind, @NonNull String language, @NonNull String content) {
            this.kind = kind;
            this.language = language;
            this.content = content;
        }
    }

    static final class InlineSpanToken {
        static final int KIND_PLAIN = 0;
        static final int KIND_BOLD = 1;
        static final int KIND_ITALIC = 2;
        static final int KIND_CODE = 3;
        static final int KIND_LINK = 4;

        final int kind;
        @NonNull final String text;
        @NonNull final String url;

        InlineSpanToken(int kind, @NonNull String text) {
            this(kind, text, "");
        }

        InlineSpanToken(int kind, @NonNull String text, @NonNull String url) {
            this.kind = kind;
            this.text = text;
            this.url = url;
        }
    }

    @NonNull
    public static CharSequence render(
            @NonNull String rawMarkdown,
            @NonNull AppThemeStyler.Palette palette,
            float density
    ) {
        if (rawMarkdown.isEmpty()) {
            return "";
        }
        List<ParsedBlock> blocks = parseBlocks(rawMarkdown);
        SpannableStringBuilder out = new SpannableStringBuilder();
        int indentPx = Math.round(14f * density);
        int quoteMarginPx = Math.round(10f * density);

        for (int i = 0; i < blocks.size(); i++) {
            ParsedBlock block = blocks.get(i);
            if (i > 0) {
                out.append('\n');
            }
            int blockStart = out.length();

            if (block.type == ParsedBlock.TYPE_DIVIDER) {
                out.append("──────────────");
                out.setSpan(new ForegroundColorSpan(palette.stroke), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }

            if (block.type == ParsedBlock.TYPE_CODE) {
                out.append(block.text);
                int end = out.length();
                if (end > blockStart) {
                    out.setSpan(new TypefaceSpan("monospace"), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new RelativeSizeSpan(0.90f), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(palette.textPrimary), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new BackgroundColorSpan(palette.surfaceElevated), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new LeadingMarginSpan.Standard(quoteMarginPx, quoteMarginPx), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                continue;
            }

            if (block.type == ParsedBlock.TYPE_BULLET) {
                out.append("•  ");
                out.setSpan(new ForegroundColorSpan(palette.primary), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new StyleSpan(Typeface.BOLD), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                appendInline(out, block.text, palette);
                out.setSpan(new LeadingMarginSpan.Standard(0, indentPx), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }

            if (block.type == ParsedBlock.TYPE_ORDERED) {
                out.append(block.prefix).append(" ");
                out.setSpan(new ForegroundColorSpan(palette.primary), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new StyleSpan(Typeface.BOLD), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                appendInline(out, block.text, palette);
                out.setSpan(new LeadingMarginSpan.Standard(0, indentPx + Math.round(4f * density)), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }

            if (block.type == ParsedBlock.TYPE_QUOTE) {
                appendInline(out, block.text, palette);
                int end = out.length();
                if (end > blockStart) {
                    out.setSpan(new QuoteSpan(palette.primary), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(palette.textSecondary), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new LeadingMarginSpan.Standard(quoteMarginPx, quoteMarginPx), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                continue;
            }

            if (block.type == ParsedBlock.TYPE_HEADING_1
                    || block.type == ParsedBlock.TYPE_HEADING_2
                    || block.type == ParsedBlock.TYPE_HEADING_3) {
                appendInline(out, block.text, palette);
                int end = out.length();
                if (end > blockStart) {
                    float scale = block.type == ParsedBlock.TYPE_HEADING_1
                            ? 1.18f
                            : (block.type == ParsedBlock.TYPE_HEADING_2 ? 1.10f : 1.04f);
                    out.setSpan(new StyleSpan(Typeface.BOLD), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new RelativeSizeSpan(scale), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(palette.textPrimary), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                continue;
            }

            appendInline(out, block.text, palette);
        }
        return out;
    }

    @NonNull
    public static String stripToPlainText(@NonNull String rawMarkdown) {
        if (rawMarkdown.isEmpty()) return "";
        List<ParsedBlock> blocks = parseBlocks(rawMarkdown);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < blocks.size(); i++) {
            ParsedBlock block = blocks.get(i);
            if (i > 0) sb.append('\n');
            if (block.type == ParsedBlock.TYPE_DIVIDER) {
                sb.append("---");
                continue;
            }
            if (block.type == ParsedBlock.TYPE_BULLET) {
                sb.append("• ");
            } else if (block.type == ParsedBlock.TYPE_ORDERED) {
                sb.append(block.prefix).append(' ');
            }
            if (block.type == ParsedBlock.TYPE_CODE) {
                sb.append(block.text);
            } else {
                for (InlineSpanToken tok : parseInlineTokens(block.text)) {
                    sb.append(tok.text);
                }
            }
        }
        return sb.toString();
    }

    private static void appendInline(
            @NonNull SpannableStringBuilder out,
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette
    ) {
        List<InlineSpanToken> tokens = parseInlineTokens(text);
        for (InlineSpanToken tok : tokens) {
            if (tok.text.isEmpty()) continue;
            int start = out.length();
            out.append(tok.text);
            int end = out.length();
            switch (tok.kind) {
                case InlineSpanToken.KIND_BOLD:
                    out.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(palette.textPrimary), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpanToken.KIND_ITALIC:
                    out.setSpan(new StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpanToken.KIND_CODE:
                    out.setSpan(new BackgroundColorSpan(palette.softPrimaryBg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(palette.primary), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new RelativeSizeSpan(0.94f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpanToken.KIND_LINK:
                    out.setSpan(new ForegroundColorSpan(palette.primary), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                default:
                    break;
            }
        }
    }

    @NonNull
    public static List<MarkdownSegment> splitSegments(@NonNull String rawMarkdown) {
        List<MarkdownSegment> segments = new ArrayList<>();
        if (rawMarkdown.isEmpty()) {
            return segments;
        }
        if (!rawMarkdown.contains("```")) {
            segments.add(new MarkdownSegment(MarkdownSegment.KIND_TEXT, "", rawMarkdown));
            return segments;
        }
        String normalized = rawMarkdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        boolean inFence = false;
        String fenceLang = "";
        StringBuilder textBuf = new StringBuilder();
        StringBuilder fenceBuf = new StringBuilder();

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("```")) {
                if (!inFence) {
                    flushTextSegment(segments, textBuf);
                    inFence = true;
                    fenceLang = trimmed.substring(3).trim();
                    fenceBuf.setLength(0);
                } else {
                    inFence = false;
                    if (fenceBuf.length() > 0) {
                        segments.add(new MarkdownSegment(MarkdownSegment.KIND_CODE_BLOCK, fenceLang, fenceBuf.toString()));
                        fenceBuf.setLength(0);
                    }
                    fenceLang = "";
                }
                continue;
            }
            if (inFence) {
                if (fenceBuf.length() > 0) fenceBuf.append('\n');
                fenceBuf.append(line);
            } else {
                if (textBuf.length() > 0) textBuf.append('\n');
                textBuf.append(line);
            }
        }
        if (inFence && fenceBuf.length() > 0) {
            segments.add(new MarkdownSegment(MarkdownSegment.KIND_CODE_BLOCK, fenceLang, fenceBuf.toString()));
        }
        flushTextSegment(segments, textBuf);
        return segments;
    }

    private static void flushTextSegment(@NonNull List<MarkdownSegment> segments, @NonNull StringBuilder textBuf) {
        if (textBuf.length() == 0) {
            return;
        }
        String text = textBuf.toString();
        textBuf.setLength(0);
        if (!text.trim().isEmpty()) {
            segments.add(new MarkdownSegment(MarkdownSegment.KIND_TEXT, "", text));
        }
    }

    @NonNull
    static List<ParsedBlock> parseBlocks(@NonNull String rawMarkdown) {
        String normalized = rawMarkdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        List<ParsedBlock> blocks = new ArrayList<>();
        boolean inFence = false;
        String fenceLang = "";
        StringBuilder fenceBuf = new StringBuilder();

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("```")) {
                if (!inFence) {
                    inFence = true;
                    fenceLang = trimmed.substring(3).trim();
                    fenceBuf.setLength(0);
                } else {
                    inFence = false;
                    if (fenceBuf.length() > 0) {
                        blocks.add(new ParsedBlock(ParsedBlock.TYPE_CODE, fenceLang, fenceBuf.toString()));
                        fenceBuf.setLength(0);
                    }
                    fenceLang = "";
                }
                continue;
            }
            if (inFence) {
                if (fenceBuf.length() > 0) fenceBuf.append('\n');
                fenceBuf.append(line);
                continue;
            }
            if (trimmed.isEmpty()) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_PARAGRAPH, "", ""));
                continue;
            }
            if (isHorizontalRule(trimmed)) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_DIVIDER, "", ""));
                continue;
            }
            if (trimmed.startsWith("### ") && trimmed.length() > 4) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_HEADING_3, "", trimmed.substring(4).trim()));
                continue;
            }
            if (trimmed.startsWith("## ") && trimmed.length() > 3) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_HEADING_2, "", trimmed.substring(3).trim()));
                continue;
            }
            if (trimmed.startsWith("# ") && trimmed.length() > 2) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_HEADING_1, "", trimmed.substring(2).trim()));
                continue;
            }
            if (trimmed.startsWith("> ") || trimmed.equals(">")) {
                String quoteText = trimmed.length() > 1 ? trimmed.substring(1).trim() : "";
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_QUOTE, "", quoteText));
                continue;
            }
            if ((trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) && trimmed.length() > 2) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_BULLET, "•", trimmed.substring(2).trim()));
                continue;
            }
            int orderedDot = findOrderedListPrefixEnd(trimmed);
            if (orderedDot > 0 && orderedDot + 1 < trimmed.length()) {
                String prefix = trimmed.substring(0, orderedDot + 1);
                String body = trimmed.substring(orderedDot + 1).trim();
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_ORDERED, prefix, body));
                continue;
            }
            blocks.add(new ParsedBlock(ParsedBlock.TYPE_PARAGRAPH, "", line));
        }

        if (inFence && fenceBuf.length() > 0) {
            blocks.add(new ParsedBlock(ParsedBlock.TYPE_CODE, fenceLang, fenceBuf.toString()));
        }
        return blocks;
    }

    @NonNull
    static List<InlineSpanToken> parseInlineTokens(@NonNull String text) {
        List<InlineSpanToken> tokens = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        int n = text.length();
        int i = 0;

        while (i < n) {
            char c = text.charAt(i);

            // Inline code: `...`
            if (c == '`') {
                int close = text.indexOf('`', i + 1);
                if (close > i + 1) {
                    flushPlain(tokens, plain);
                    tokens.add(new InlineSpanToken(InlineSpanToken.KIND_CODE, text.substring(i + 1, close)));
                    i = close + 1;
                    continue;
                }
            }

            // Bold: **...**
            if (c == '*' && i + 1 < n && text.charAt(i + 1) == '*') {
                int close = text.indexOf("**", i + 2);
                if (close > i + 2) {
                    flushPlain(tokens, plain);
                    tokens.add(new InlineSpanToken(InlineSpanToken.KIND_BOLD, text.substring(i + 2, close)));
                    i = close + 2;
                    continue;
                }
            }

            // Markdown link: [label](url)
            if (c == '[') {
                int closeBracket = text.indexOf(']', i + 1);
                if (closeBracket > i + 1 && closeBracket + 1 < n && text.charAt(closeBracket + 1) == '(') {
                    int closeParen = text.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 2) {
                        flushPlain(tokens, plain);
                        tokens.add(new InlineSpanToken(
                                InlineSpanToken.KIND_LINK,
                                text.substring(i + 1, closeBracket),
                                text.substring(closeBracket + 2, closeParen).trim()
                        ));
                        i = closeParen + 1;
                        continue;
                    }
                }
            }

            // Single italic: *...* (only when not whitespace immediately after opening '*')
            if (c == '*' && i + 1 < n && !Character.isWhitespace(text.charAt(i + 1))) {
                int close = text.indexOf('*', i + 1);
                if (close > i + 1 && !Character.isWhitespace(text.charAt(close - 1))) {
                    flushPlain(tokens, plain);
                    tokens.add(new InlineSpanToken(InlineSpanToken.KIND_ITALIC, text.substring(i + 1, close)));
                    i = close + 1;
                    continue;
                }
            }

            plain.append(c);
            i++;
        }
        flushPlain(tokens, plain);
        return tokens;
    }

    private static void flushPlain(@NonNull List<InlineSpanToken> tokens, @NonNull StringBuilder plain) {
        if (plain.length() > 0) {
            tokens.add(new InlineSpanToken(InlineSpanToken.KIND_PLAIN, plain.toString()));
            plain.setLength(0);
        }
    }

    private static boolean isHorizontalRule(@NonNull String trimmed) {
        if (trimmed.length() < 3) return false;
        char first = trimmed.charAt(0);
        if (first != '-' && first != '*' && first != '_') return false;
        int count = 0;
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch == first) {
                count++;
            } else if (!Character.isWhitespace(ch)) {
                return false;
            }
        }
        return count >= 3;
    }

    private static int findOrderedListPrefixEnd(@NonNull String trimmed) {
        int i = 0;
        int n = trimmed.length();
        while (i < n && i < 3 && Character.isDigit(trimmed.charAt(i))) {
            i++;
        }
        if (i == 0 || i >= n) return -1;
        char sep = trimmed.charAt(i);
        if ((sep == '.' || sep == '、') && i + 1 < n && Character.isWhitespace(trimmed.charAt(i + 1))) {
            return i;
        }
        return -1;
    }
}
