package com.example.livecamera;

import static org.junit.Assert.assertEquals;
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
}
