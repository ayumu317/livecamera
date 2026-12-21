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
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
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
        static final int TYPE_HEADING_4 = 9;

        final int type;
        @NonNull final String prefix;
        @NonNull final String text;

        ParsedBlock(int type, @NonNull String prefix, @NonNull String text) {
            this.type = type;
            this.prefix = prefix;
            this.text = text;
        }
    }

    public static final class TableData {
        public static final int ALIGN_LEFT = 0;
        public static final int ALIGN_CENTER = 1;
        public static final int ALIGN_RIGHT = 2;

        @NonNull public final List<String> headers;
        @NonNull public final List<Integer> alignments;
        @NonNull public final List<List<String>> rows;

        public TableData(
                @NonNull List<String> headers,
                @NonNull List<Integer> alignments,
                @NonNull List<List<String>> rows
        ) {
            this.headers = Collections.unmodifiableList(new ArrayList<>(headers));
            this.alignments = Collections.unmodifiableList(new ArrayList<>(alignments));
            List<List<String>> copiedRows = new ArrayList<>(rows.size());
            for (List<String> row : rows) {
                copiedRows.add(Collections.unmodifiableList(new ArrayList<>(row)));
            }
            this.rows = Collections.unmodifiableList(copiedRows);
        }
    }

    public static final class MarkdownSegment {
        public static final int KIND_TEXT = 0;
        public static final int KIND_CODE_BLOCK = 1;
        public static final int KIND_TABLE = 2;

        public final int kind;
        @NonNull public final String language;
        @NonNull public final String content;
        @Nullable public final TableData table;

        public MarkdownSegment(int kind, @NonNull String language, @NonNull String content) {
            this(kind, language, content, null);
        }

        public MarkdownSegment(
                int kind,
                @NonNull String language,
                @NonNull String content,
                @Nullable TableData table
        ) {
            this.kind = kind;
            this.language = language;
            this.content = content;
            this.table = table;
        }
    }

    private static final class ParsedTableMatch {
        @NonNull final TableData tableData;
        @NonNull final String rawMarkdown;
        final int nextLineIndex;

        ParsedTableMatch(
                @NonNull TableData tableData,
                @NonNull String rawMarkdown,
                int nextLineIndex
        ) {
            this.tableData = tableData;
            this.rawMarkdown = rawMarkdown;
            this.nextLineIndex = nextLineIndex;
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

    public static boolean containsStructuredBlocks(@NonNull String rawMarkdown) {
        return rawMarkdown.contains("```") || containsTable(rawMarkdown);
    }

    public static boolean containsTable(@NonNull String rawMarkdown) {
        if (rawMarkdown.indexOf('|') < 0 || rawMarkdown.indexOf('-') < 0) {
            return false;
        }
        String normalized = rawMarkdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        boolean inFence = false;
        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (trimmed.startsWith("```")) {
                inFence = !inFence;
                continue;
            }
            if (inFence) {
                continue;
            }
            if (tryParseTableAt(lines, i) != null) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    public static CharSequence renderInline(
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (text.isEmpty()) {
            return "";
        }
        SpannableStringBuilder out = new SpannableStringBuilder();
        appendInline(out, text, palette);
        return out;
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
        int firstNonBlank = 0;
        while (firstNonBlank < blocks.size() && isBlankParagraph(blocks.get(firstNonBlank))) {
            firstNonBlank++;
        }
        int lastNonBlank = blocks.size() - 1;
        while (lastNonBlank >= firstNonBlank && isBlankParagraph(blocks.get(lastNonBlank))) {
            lastNonBlank--;
        }
        if (firstNonBlank > lastNonBlank) {
            return "";
        }

        SpannableStringBuilder out = new SpannableStringBuilder();
        int listLeadPx = Math.round(2f * density);
        int indentPx = Math.round(16f * density);
        int quoteMarginPx = Math.round(10f * density);
        boolean lastWasBlankSpacer = false;
        boolean lastWasHeading = false;

        for (int i = firstNonBlank; i <= lastNonBlank; i++) {
            ParsedBlock block = blocks.get(i);
            if (isBlankParagraph(block)) {
                if (!lastWasBlankSpacer && out.length() > 0) {
                    out.append('\n');
                    int spacerStart = out.length();
                    out.append('\u200B');
                    out.setSpan(new RelativeSizeSpan(0.42f), spacerStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    lastWasBlankSpacer = true;
                    lastWasHeading = false;
                }
                continue;
            }

            boolean isHeading = isHeadingBlock(block.type);
            if (out.length() > 0) {
                if (isHeading && !lastWasBlankSpacer && !lastWasHeading) {
                    out.append('\n');
                    int spacerStart = out.length();
                    out.append('\u200B');
                    out.setSpan(new RelativeSizeSpan(0.36f), spacerStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                out.append('\n');
            }
            lastWasBlankSpacer = false;
            lastWasHeading = isHeading;
            int blockStart = out.length();

            if (block.type == ParsedBlock.TYPE_DIVIDER) {
                out.append("────────────────");
                out.setSpan(new ForegroundColorSpan(palette.stroke), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(0.85f), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
                out.setSpan(new LeadingMarginSpan.Standard(listLeadPx, indentPx), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }

            if (block.type == ParsedBlock.TYPE_ORDERED) {
                out.append(block.prefix).append(" ");
                out.setSpan(new ForegroundColorSpan(palette.primary), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new StyleSpan(Typeface.BOLD), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                appendInline(out, block.text, palette);
                out.setSpan(new LeadingMarginSpan.Standard(listLeadPx, indentPx + Math.round(6f * density)), blockStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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

            if (isHeading) {
                appendInline(out, block.text, palette);
                int end = out.length();
                if (end > blockStart) {
                    float scale;
                    if (block.type == ParsedBlock.TYPE_HEADING_1) {
                        scale = 1.20f;
                    } else if (block.type == ParsedBlock.TYPE_HEADING_2) {
                        scale = 1.12f;
                    } else if (block.type == ParsedBlock.TYPE_HEADING_3) {
                        scale = 1.05f;
                    } else {
                        scale = 1.00f;
                    }
                    out.setSpan(new StyleSpan(Typeface.BOLD), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    if (scale != 1.00f) {
                        out.setSpan(new RelativeSizeSpan(scale), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    out.setSpan(new ForegroundColorSpan(palette.textPrimary), blockStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                continue;
            }

            appendInline(out, block.text, palette);
        }
        return out;
    }

    private static boolean isBlankParagraph(@NonNull ParsedBlock block) {
        return block.type == ParsedBlock.TYPE_PARAGRAPH && block.text.trim().isEmpty();
    }

    private static boolean isHeadingBlock(int type) {
        return type == ParsedBlock.TYPE_HEADING_1
                || type == ParsedBlock.TYPE_HEADING_2
                || type == ParsedBlock.TYPE_HEADING_3
                || type == ParsedBlock.TYPE_HEADING_4;
    }

    @NonNull
    public static String stripToPlainText(@NonNull String rawMarkdown) {
        if (rawMarkdown.isEmpty()) return "";
        if (!containsTable(rawMarkdown)) {
            return stripBlocksToPlainText(rawMarkdown);
        }
        List<MarkdownSegment> segments = splitSegments(rawMarkdown);
        StringBuilder sb = new StringBuilder();
        for (MarkdownSegment seg : segments) {
            String part;
            if (seg.kind == MarkdownSegment.KIND_TABLE && seg.table != null) {
                part = formatTableAsPlainText(seg.table);
            } else if (seg.kind == MarkdownSegment.KIND_CODE_BLOCK) {
                part = seg.content;
            } else {
                part = stripBlocksToPlainText(seg.content);
            }
            if (!part.isEmpty()) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(part);
            }
        }
        return sb.toString();
    }

    @NonNull
    private static String stripBlocksToPlainText(@NonNull String rawMarkdown) {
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
                appendStrippedInline(sb, block.text);
            }
        }
        return sb.toString();
    }

    @NonNull
    private static String formatTableAsPlainText(@NonNull TableData table) {
        StringBuilder sb = new StringBuilder();
        String headerLine = joinPlainCells(table.headers);
        if (!headerLine.isEmpty()) {
            sb.append(headerLine);
        }
        for (List<String> row : table.rows) {
            String rowLine = joinPlainCells(row);
            if (!rowLine.isEmpty()) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(rowLine);
            }
        }
        return sb.toString();
    }

    @NonNull
    private static String joinPlainCells(@NonNull List<String> cells) {
        StringBuilder line = new StringBuilder();
        for (String cell : cells) {
            StringBuilder plainCell = new StringBuilder();
            appendStrippedInline(plainCell, cell);
            String cleaned = plainCell.toString().trim();
            if (!cleaned.isEmpty()) {
                if (line.length() > 0) line.append(" · ");
                line.append(cleaned);
            }
        }
        return line.toString();
    }

    private static void appendStrippedInline(@NonNull StringBuilder out, @NonNull String text) {
        for (InlineSpanToken tok : parseInlineTokens(text)) {
            out.append(tok.text);
        }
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
                    ResearchLinks.appendLink(out, start, end, tok.text, tok.url);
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
        if (!containsStructuredBlocks(rawMarkdown)) {
            segments.add(new MarkdownSegment(MarkdownSegment.KIND_TEXT, "", rawMarkdown));
            return segments;
        }
        String normalized = rawMarkdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        boolean inFence = false;
        String fenceLang = "";
        StringBuilder textBuf = new StringBuilder();
        StringBuilder fenceBuf = new StringBuilder();

        int i = 0;
        while (i < lines.length) {
            String line = lines[i];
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
                i++;
                continue;
            }
            if (inFence) {
                if (fenceBuf.length() > 0) fenceBuf.append('\n');
                fenceBuf.append(line);
                i++;
                continue;
            }
            ParsedTableMatch tableMatch = tryParseTableAt(lines, i);
            if (tableMatch != null) {
                flushTextSegment(segments, textBuf);
                segments.add(new MarkdownSegment(
                        MarkdownSegment.KIND_TABLE,
                        "",
                        tableMatch.rawMarkdown,
                        tableMatch.tableData
                ));
                i = tableMatch.nextLineIndex;
                continue;
            }
            if (textBuf.length() > 0) textBuf.append('\n');
            textBuf.append(line);
            i++;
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
        String text = trimOuterBlankLines(textBuf.toString());
        textBuf.setLength(0);
        if (!text.isEmpty()) {
            segments.add(new MarkdownSegment(MarkdownSegment.KIND_TEXT, "", text));
        }
    }

    @NonNull
    private static String trimOuterBlankLines(@NonNull String text) {
        String[] lines = text.split("\n", -1);
        int start = 0;
        while (start < lines.length && lines[start].trim().isEmpty()) {
            start++;
        }
        int end = lines.length - 1;
        while (end >= start && lines[end].trim().isEmpty()) {
            end--;
        }
        if (start > end) {
            return "";
        }
        if (start == 0 && end == lines.length - 1) {
            return text;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = start; i <= end; i++) {
            if (i > start) sb.append('\n');
            sb.append(lines[i]);
        }
        return sb.toString();
    }

    @Nullable
    private static ParsedTableMatch tryParseTableAt(@NonNull String[] lines, int startIndex) {
        if (startIndex + 2 >= lines.length) {
            return null;
        }
        String headerTrimmed = lines[startIndex].trim();
        if (headerTrimmed.isEmpty() || headerTrimmed.startsWith("```") || !hasUnescapedPipe(headerTrimmed)) {
            return null;
        }
        if (parseTableSeparator(headerTrimmed) != null) {
            return null;
        }
        List<String> headers = splitTableRow(headerTrimmed);
        if (headers == null || headers.isEmpty()) {
            return null;
        }
        String sepTrimmed = lines[startIndex + 1].trim();
        List<Integer> alignments = parseTableSeparator(sepTrimmed);
        if (alignments == null || alignments.size() != headers.size()) {
            return null;
        }

        int colCount = headers.size();
        List<List<String>> rows = new ArrayList<>();
        int idx = startIndex + 2;
        while (idx < lines.length) {
            String rowTrimmed = lines[idx].trim();
            if (rowTrimmed.isEmpty()
                    || rowTrimmed.startsWith("```")
                    || isHorizontalRule(rowTrimmed)
                    || !hasUnescapedPipe(rowTrimmed)
                    || parseTableSeparator(rowTrimmed) != null) {
                break;
            }
            List<String> cells = splitTableRow(rowTrimmed);
            if (cells == null || cells.isEmpty()) {
                break;
            }
            List<String> normalizedRow = new ArrayList<>(colCount);
            for (int c = 0; c < colCount; c++) {
                normalizedRow.add(c < cells.size() ? cells.get(c) : "");
            }
            rows.add(normalizedRow);
            idx++;
        }

        if (rows.isEmpty()) {
            return null;
        }

        StringBuilder raw = new StringBuilder();
        for (int lineIdx = startIndex; lineIdx < idx; lineIdx++) {
            if (lineIdx > startIndex) raw.append('\n');
            raw.append(lines[lineIdx]);
        }
        return new ParsedTableMatch(new TableData(headers, alignments, rows), raw.toString(), idx);
    }

    @Nullable
    private static List<Integer> parseTableSeparator(@NonNull String trimmedLine) {
        if (trimmedLine.isEmpty() || !hasUnescapedPipe(trimmedLine)) {
            return null;
        }
        List<String> cells = splitTableRow(trimmedLine);
        if (cells == null || cells.isEmpty()) {
            return null;
        }
        if (cells.size() == 1 && (!trimmedLine.startsWith("|") || !endsWithUnescapedPipe(trimmedLine))) {
            return null;
        }
        List<Integer> alignments = new ArrayList<>(cells.size());
        for (String cell : cells) {
            if (cell.isEmpty()) {
                return null;
            }
            boolean leftColon = cell.charAt(0) == ':';
            boolean rightColon = cell.length() > 1 && cell.charAt(cell.length() - 1) == ':';
            int start = leftColon ? 1 : 0;
            int end = rightColon ? cell.length() - 1 : cell.length();
            if (start >= end) {
                return null;
            }
            int dashCount = 0;
            for (int i = start; i < end; i++) {
                if (cell.charAt(i) != '-') {
                    return null;
                }
                dashCount++;
            }
            if (dashCount < 1) {
                return null;
            }
            if (leftColon && rightColon) {
                alignments.add(TableData.ALIGN_CENTER);
            } else if (rightColon) {
                alignments.add(TableData.ALIGN_RIGHT);
            } else {
                alignments.add(TableData.ALIGN_LEFT);
            }
        }
        return alignments;
    }

    @Nullable
    private static List<String> splitTableRow(@NonNull String trimmedLine) {
        if (!hasUnescapedPipe(trimmedLine)) {
            return null;
        }
        int start = trimmedLine.startsWith("|") ? 1 : 0;
        int end = endsWithUnescapedPipe(trimmedLine) ? trimmedLine.length() - 1 : trimmedLine.length();
        if (start > end) {
            return null;
        }
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        int lastTick = end > start ? trimmedLine.lastIndexOf('`', end - 1) : -1;
        boolean inCode = false;
        int i = start;
        while (i < end) {
            char ch = trimmedLine.charAt(i);
            if (ch == '\\' && i + 1 < end && trimmedLine.charAt(i + 1) == '|') {
                cell.append('|');
                i += 2;
                continue;
            }
            if (ch == '`') {
                if (!inCode) {
                    if (i < lastTick) {
                        inCode = true;
                    }
                } else {
                    inCode = false;
                }
                cell.append(ch);
                i++;
                continue;
            }
            if (ch == '|' && !inCode) {
                cells.add(cell.toString().trim());
                cell.setLength(0);
                i++;
                continue;
            }
            cell.append(ch);
            i++;
        }
        cells.add(cell.toString().trim());
        return cells;
    }

    private static boolean hasUnescapedPipe(@NonNull String s) {
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < n && s.charAt(i + 1) == '|') {
                i++;
                continue;
            }
            if (ch == '|') {
                return true;
            }
        }
        return false;
    }

    private static boolean endsWithUnescapedPipe(@NonNull String s) {
        int len = s.length();
        if (len == 0 || s.charAt(len - 1) != '|') {
            return false;
        }
        int backslashes = 0;
        for (int i = len - 2; i >= 0 && s.charAt(i) == '\\'; i--) {
            backslashes++;
        }
        return (backslashes % 2) == 0;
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
            if (trimmed.startsWith("###### ") && trimmed.length() > 7) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_HEADING_4, "", trimmed.substring(7).trim()));
                continue;
            }
            if (trimmed.startsWith("##### ") && trimmed.length() > 6) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_HEADING_4, "", trimmed.substring(6).trim()));
                continue;
            }
            if (trimmed.startsWith("#### ") && trimmed.length() > 5) {
                blocks.add(new ParsedBlock(ParsedBlock.TYPE_HEADING_4, "", trimmed.substring(5).trim()));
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
