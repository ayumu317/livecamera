package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class AgentMarkdownRendererTest {

    @Test
    public void parseBlocks_handlesHeadingsListsQuotesDividersAndCodeFences() {
        String md = "# 台场巡礼半日路线\n"
                + "## 推荐顺路顺序\n"
                + "1. **梦之大桥** · 步行 `11分钟`\n"
                + "- 避开正午逆光，推荐 `16:30`\n"
                + "> 小贴士：带上广角镜头拍全景\n"
                + "---\n"
                + "```\n"
                + "35.6298, 139.7942\n"
                + "```";

        List<AgentMarkdownRenderer.ParsedBlock> blocks = AgentMarkdownRenderer.parseBlocks(md);
        assertEquals(7, blocks.size());
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_HEADING_1, blocks.get(0).type);
        assertEquals("台场巡礼半日路线", blocks.get(0).text);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_HEADING_2, blocks.get(1).type);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_ORDERED, blocks.get(2).type);
        assertEquals("1.", blocks.get(2).prefix);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_BULLET, blocks.get(3).type);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_QUOTE, blocks.get(4).type);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_DIVIDER, blocks.get(5).type);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_CODE, blocks.get(6).type);
        assertEquals("35.6298, 139.7942", blocks.get(6).text);
    }

    @Test
    public void parseInlineTokens_extractsBoldItalicCodeAndLinksCleanly() {
        String line = "前往 **须贺神社**，参考 [Anitabi机位](https://anitabi.cn/spot/1)，推荐 `16:30` *顺光* 拍摄。";
        List<AgentMarkdownRenderer.InlineSpanToken> tokens = AgentMarkdownRenderer.parseInlineTokens(line);

        boolean hasBold = false;
        boolean hasLink = false;
        boolean hasCode = false;
        boolean hasItalic = false;
        for (AgentMarkdownRenderer.InlineSpanToken tok : tokens) {
            if (tok.kind == AgentMarkdownRenderer.InlineSpanToken.KIND_BOLD && "须贺神社".equals(tok.text)) {
                hasBold = true;
            } else if (tok.kind == AgentMarkdownRenderer.InlineSpanToken.KIND_LINK && "Anitabi机位".equals(tok.text)) {
                hasLink = true;
            } else if (tok.kind == AgentMarkdownRenderer.InlineSpanToken.KIND_CODE && "16:30".equals(tok.text)) {
                hasCode = true;
            } else if (tok.kind == AgentMarkdownRenderer.InlineSpanToken.KIND_ITALIC && "顺光".equals(tok.text)) {
                hasItalic = true;
            }
        }
        assertTrue(hasBold);
        assertTrue(hasLink);
        assertTrue(hasCode);
        assertTrue(hasItalic);
    }

    @Test
    public void stripToPlainText_removesMarkdownMarkersWithoutLosingContent() {
        String md = "## 拍摄建议\n- 机位：**梦之大桥**（`16:30` 顺光）\n1. 参考 [官方地图](https://example.com)";
        String plain = AgentMarkdownRenderer.stripToPlainText(md);
        assertEquals("拍摄建议\n• 机位：梦之大桥（16:30 顺光）\n1. 参考 官方地图", plain);
    }

    @Test
    public void parseBlocks_and_splitSegments_captureFenceLanguagesAndInterleavedCodeBlocks() {
        String md = "前缀说明：\n"
                + "```json\n"
                + "{\"spot\":\"须贺神社\"}\n"
                + "```\n"
                + "补充 **黄金光线** 提示。\n"
                + "```\n"
                + "35.6852, 139.7224";

        List<AgentMarkdownRenderer.ParsedBlock> blocks = AgentMarkdownRenderer.parseBlocks(md);
        assertEquals(4, blocks.size());
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_CODE, blocks.get(1).type);
        assertEquals("json", blocks.get(1).prefix);
        assertEquals("{\"spot\":\"须贺神社\"}", blocks.get(1).text);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_CODE, blocks.get(3).type);
        assertEquals("", blocks.get(3).prefix);
        assertEquals("35.6852, 139.7224", blocks.get(3).text);

        List<AgentMarkdownRenderer.MarkdownSegment> segments = AgentMarkdownRenderer.splitSegments(md);
        assertEquals(4, segments.size());
        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_TEXT, segments.get(0).kind);
        assertEquals("前缀说明：", segments.get(0).content);
        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_CODE_BLOCK, segments.get(1).kind);
        assertEquals("json", segments.get(1).language);
        assertEquals("{\"spot\":\"须贺神社\"}", segments.get(1).content);
        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_TEXT, segments.get(2).kind);
        assertEquals("补充 **黄金光线** 提示。", segments.get(2).content);
        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_CODE_BLOCK, segments.get(3).kind);
        assertEquals("", segments.get(3).language);
        assertEquals("35.6852, 139.7224", segments.get(3).content);
    }

    @Test
    public void parseInlineTokens_preservesLinkUrl() {
        List<AgentMarkdownRenderer.InlineSpanToken> tokens = AgentMarkdownRenderer.parseInlineTokens(
                "点击 [官方机位](https://anitabi.cn/spot/42) 查看详情"
        );
        String capturedUrl = "";
        for (AgentMarkdownRenderer.InlineSpanToken tok : tokens) {
            if (tok.kind == AgentMarkdownRenderer.InlineSpanToken.KIND_LINK) {
                capturedUrl = tok.url;
            }
        }
        assertEquals("https://anitabi.cn/spot/42", capturedUrl);
    }

    @Test
    public void splitSegments_parsesChineseThreeColumnGfmTableAndEscapedPipes() {
        String md = "| # | 问题 | 影响 |\n"
                + "|---|:---:|---:|\n"
                + "| 1 | **表格未渲染** | 原始 `|` 与 `---` 暴露 |\n"
                + "| 2 | 转义竖线 `a \\| b` | 不应错误拆列 |";

        assertTrue(AgentMarkdownRenderer.containsTable(md));
        assertTrue(AgentMarkdownRenderer.containsStructuredBlocks(md));

        List<AgentMarkdownRenderer.MarkdownSegment> segments = AgentMarkdownRenderer.splitSegments(md);
        assertEquals(1, segments.size());
        AgentMarkdownRenderer.MarkdownSegment seg = segments.get(0);
        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_TABLE, seg.kind);
        assertNotNull(seg.table);
        assertEquals(3, seg.table.headers.size());
        assertEquals("#", seg.table.headers.get(0));
        assertEquals("问题", seg.table.headers.get(1));
        assertEquals("影响", seg.table.headers.get(2));
        assertEquals(Integer.valueOf(AgentMarkdownRenderer.TableData.ALIGN_LEFT), seg.table.alignments.get(0));
        assertEquals(Integer.valueOf(AgentMarkdownRenderer.TableData.ALIGN_CENTER), seg.table.alignments.get(1));
        assertEquals(Integer.valueOf(AgentMarkdownRenderer.TableData.ALIGN_RIGHT), seg.table.alignments.get(2));

        assertEquals(2, seg.table.rows.size());
        assertEquals("1", seg.table.rows.get(0).get(0));
        assertEquals("**表格未渲染**", seg.table.rows.get(0).get(1));
        assertEquals("原始 `|` 与 `---` 暴露", seg.table.rows.get(0).get(2));
        assertEquals("2", seg.table.rows.get(1).get(0));
        assertEquals("转义竖线 `a | b`", seg.table.rows.get(1).get(1));
        assertEquals("不应错误拆列", seg.table.rows.get(1).get(2));
    }

    @Test
    public void splitSegments_handlesOptionalOuterPipesAndIgnoresNonTables() {
        String borderlessTable = "机位 | 推荐时段\n"
                + ":--- | ---:\n"
                + "须贺神社 | 16:30";
        assertTrue(AgentMarkdownRenderer.containsTable(borderlessTable));
        List<AgentMarkdownRenderer.MarkdownSegment> tableSegs = AgentMarkdownRenderer.splitSegments(borderlessTable);
        assertEquals(1, tableSegs.size());
        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_TABLE, tableSegs.get(0).kind);
        assertNotNull(tableSegs.get(0).table);
        assertEquals("机位", tableSegs.get(0).table.headers.get(0));
        assertEquals("须贺神社", tableSegs.get(0).table.rows.get(0).get(0));
        assertEquals("16:30", tableSegs.get(0).table.rows.get(0).get(1));

        // Pipe text without separator or without data rows must not be parsed as table
        String proseWithPipe = "路线 A | 路线 B\n---\n优先选择台场";
        assertFalse(AgentMarkdownRenderer.containsTable(proseWithPipe));

        String headerOnlyStreaming = "| # | 问题 | 影响 |\n|---|---|---|";
        assertFalse(AgentMarkdownRenderer.containsTable(headerOnlyStreaming));

        String tableInsideFence = "```markdown\n| # | 问题 |\n|---|---|\n| 1 | 示例 |\n```";
        assertFalse(AgentMarkdownRenderer.containsTable(tableInsideFence));
        assertTrue(AgentMarkdownRenderer.containsStructuredBlocks(tableInsideFence));
        List<AgentMarkdownRenderer.MarkdownSegment> fenceSegs = AgentMarkdownRenderer.splitSegments(tableInsideFence);
        assertEquals(1, fenceSegs.size());
        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_CODE_BLOCK, fenceSegs.get(0).kind);
    }

    @Test
    public void splitSegments_interleavesProseTableAndFencedCodeBlock() {
        String md = "#### 问题排查清单\n\n"
                + "| # | 问题 | 影响 |\n"
                + "|---|---|---|\n"
                + "| 1 | 缺少表格卡片 | 移动端阅读困难 |\n"
                + "| 2 | 缺少行内样式 | **重点** 不突出 |\n\n"
                + "修复后验证命令：\n"
                + "```bash\n"
                + "./gradlew testDebugUnitTest\n"
                + "```\n"
                + "以上为全部结论。";

        List<AgentMarkdownRenderer.MarkdownSegment> segments = AgentMarkdownRenderer.splitSegments(md);
        assertEquals(5, segments.size());

        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_TEXT, segments.get(0).kind);
        assertEquals("#### 问题排查清单", segments.get(0).content);

        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_TABLE, segments.get(1).kind);
        assertNotNull(segments.get(1).table);
        assertEquals(2, segments.get(1).table.rows.size());
        assertEquals("缺少表格卡片", segments.get(1).table.rows.get(0).get(1));

        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_TEXT, segments.get(2).kind);
        assertEquals("修复后验证命令：", segments.get(2).content);

        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_CODE_BLOCK, segments.get(3).kind);
        assertEquals("bash", segments.get(3).language);
        assertEquals("./gradlew testDebugUnitTest", segments.get(3).content);

        assertEquals(AgentMarkdownRenderer.MarkdownSegment.KIND_TEXT, segments.get(4).kind);
        assertEquals("以上为全部结论。", segments.get(4).content);
    }

    @Test
    public void parseBlocks_supportsLevel4Headings() {
        String md = "### 三级标题\n#### 四级小节标题\n正文说明";
        List<AgentMarkdownRenderer.ParsedBlock> blocks = AgentMarkdownRenderer.parseBlocks(md);
        assertEquals(3, blocks.size());
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_HEADING_3, blocks.get(0).type);
        assertEquals("三级标题", blocks.get(0).text);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_HEADING_4, blocks.get(1).type);
        assertEquals("四级小节标题", blocks.get(1).text);
        assertEquals(AgentMarkdownRenderer.ParsedBlock.TYPE_PARAGRAPH, blocks.get(2).type);
    }

    @Test
    public void stripToPlainText_convertsTablesIntoCleanReadableText() {
        String md = "#### 巡礼排查\n"
                + "| # | 问题 | 影响 |\n"
                + "|---|---|---|\n"
                + "| 1 | **路线绕路** | 多步行 `15分钟` |\n"
                + "| 2 | [闭馆时段](https://example.com) | 无法入场 |\n"
                + "建议按顺路调整。";

        String plain = AgentMarkdownRenderer.stripToPlainText(md);
        assertFalse(plain.contains("|---|"));
        assertFalse(plain.contains("| # |"));
        assertEquals(
                "巡礼排查\n"
                        + "# · 问题 · 影响\n"
                        + "1 · 路线绕路 · 多步行 15分钟\n"
                        + "2 · 闭馆时段 · 无法入场\n"
                        + "建议按顺路调整。",
                plain
        );
    }
}
