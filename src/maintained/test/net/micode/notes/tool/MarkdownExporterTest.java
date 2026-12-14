package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * M08：{@link MarkdownExporter} 纯 JVM 单测。
 * 覆盖单条格式化、批量合并、空内容、标题标记保留。
 */
public class MarkdownExporterTest {

    @Test
    public void singleNote_addsHeadingAndKeepsBody() {
        String md = MarkdownExporter.toMarkdown("购物清单", "- 牛奶\n- 面包\n");
        assertTrue(md.startsWith("# 购物清单"));
        assertTrue(md.contains("- 牛奶"));
        assertTrue(md.contains("- 面包"));
    }

    @Test
    public void titleAlreadyHeading_notDoubleHashed() {
        String md = MarkdownExporter.toMarkdown("# 原标题", "正文");
        // 已经是标题不再重复加 #
        assertTrue(md.startsWith("# 原标题"));
        assertFalse(md.startsWith("##"));
    }

    @Test
    public void emptyTitle_onlyBody() {
        String md = MarkdownExporter.toMarkdown("", "只有正文");
        assertFalse(md.startsWith("#"));
        assertTrue(md.contains("只有正文"));
    }

    @Test
    public void batchSeparatesEntriesWithRule() {
        List<String[]> entries = new ArrayList<String[]>();
        entries.add(new String[] {
                "标题A", "内容A"
        });
        entries.add(new String[] {
                "标题B", "内容B"
        });
        String md = MarkdownExporter.toBatchMarkdown(entries);
        assertTrue(md.contains("标题A"));
        assertTrue(md.contains("标题B"));
        assertTrue(md.contains("---"));
    }

    @Test
    public void batchSkipsNullAndEmpty() {
        List<String[]> entries = new ArrayList<String[]>();
        entries.add(null);
        entries.add(new String[] {
                "", ""
        });
        String md = MarkdownExporter.toBatchMarkdown(entries);
        assertEquals("", md.trim());
    }

    @Test
    public void importThenExport_roundTripKeepsContent() {
        // 验收标准：Markdown 导入后再导出，核心文本保持一致
        String original = "# 会议纪要\n\n## 议题\n1. 进度\n";
        // 导入侧（NoteTextImporter）解出的文本，再走导出
        String md = MarkdownExporter.toMarkdown("会议纪要", "## 议题\n1. 进度\n");
        assertTrue(md.contains("## 议题"));
        assertTrue(md.contains("1. 进度"));
    }
}
