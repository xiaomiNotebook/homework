package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import net.micode.notes.tool.SummaryParser.Summary;

/**
 * M03 摘要解析逻辑的单元测试：不依赖 Android 与网络。
 */
public class SummaryParserTest {

    @Test
    public void parseReadsSummaryPointsAndKeywords() {
        String raw = "{\"summary\":\"这是一条会议摘要\",\"keyPoints\":[\"确认发布时间\",\"明确分工\"],"
                + "\"keywords\":[\"会议\",\"排期\"]}";
        Summary result = SummaryParser.parse(raw);
        assertEquals("这是一条会议摘要", result.summary);
        assertEquals(2, result.keyPoints.size());
        assertEquals("确认发布时间", result.keyPoints.get(0));
        assertEquals(2, result.keywords.size());
    }

    @Test
    public void parseStripsMarkdownCodeFence() {
        String raw = "```json\n{\"summary\":\"带代码围栏\",\"keyPoints\":[],\"keywords\":[]}\n```";
        Summary result = SummaryParser.parse(raw);
        assertEquals("带代码围栏", result.summary);
        assertTrue(result.keyPoints.isEmpty());
    }

    @Test
    public void parseHandlesEmptyAndMalformedInput() {
        assertTrue(SummaryParser.parse(null).isEmpty());
        assertTrue(SummaryParser.parse("").isEmpty());
        assertTrue(SummaryParser.parse("not a json").isEmpty());
        assertTrue(SummaryParser.parse("{}").isEmpty());
    }

    @Test
    public void parseClipsOverlongAndExcessItems() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longText.append('字');
        }
        StringBuilder raw = new StringBuilder("{\"summary\":\"");
        raw.append(longText).append("\",\"keyPoints\":[");
        for (int i = 0; i < 9; i++) {
            if (i > 0) {
                raw.append(',');
            }
            raw.append("\"点").append(i).append('"');
        }
        raw.append("],\"keywords\":[]}");

        Summary result = SummaryParser.parse(raw.toString());
        assertEquals(160, result.summary.length());
        assertEquals(5, result.keyPoints.size());
    }
}
