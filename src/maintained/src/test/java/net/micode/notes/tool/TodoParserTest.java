
package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * M04 待办事项解析逻辑的单元测试。
 * 验证正常解析、格式兼容、字段缺失及异常输入处理。
 */
public class TodoParserTest {

    @Test
    public void parseReadsStandardJsonWithAllFields() {
        String raw = "{\"todos\":["
                + "{\"title\":\"完成报告\",\"date\":\"2026-12-10\",\"priority\":\"高\"},"
                + "{\"title\":\"整理代码\",\"date\":\"2026-12-11\",\"priority\":\"中\"},"
                + "{\"title\":\"提交作业\",\"date\":\"2026-12-12\",\"priority\":\"低\"}"
                + "]}";

        TodoParser.Result result = TodoParser.parse(raw);

        assertTrue(result.isSuccess());
        assertEquals(TodoParser.Error.NONE, result.error);
        assertEquals(3, result.items.size());

        assertEquals("完成报告", result.items.get(0).getTitle());
        assertEquals("2026-12-10", result.items.get(0).getDate());
        assertEquals("高", result.items.get(0).getPriority());
    }

    @Test
    public void parseStripsMarkdownCodeFence() {
        String raw = "```json\n"
                + "{\"todos\":[{\"title\":\"完成测试\"}]}\n"
                + "```";

        TodoParser.Result result = TodoParser.parse(raw);

        assertTrue(result.isSuccess());
        assertEquals(1, result.items.size());
        assertEquals("完成测试", result.items.get(0).getTitle());
    }

    @Test
    public void parseExtractsJsonFromExplanationText() {
        String raw = "以下是提取出的待办事项：\n"
                + "{\"todos\":[{\"title\":\"检查程序\"}]}\n"
                + "以上是任务清单。";

        TodoParser.Result result = TodoParser.parse(raw);

        assertTrue(result.isSuccess());
        assertEquals(1, result.items.size());
        assertEquals("检查程序", result.items.get(0).getTitle());
    }

    @Test
    public void parsePreservesTodoOrder() {
        String raw = "{\"todos\":["
                + "{\"title\":\"第一项\"},"
                + "{\"title\":\"第二项\"},"
                + "{\"title\":\"第三项\"}"
                + "]}";

        TodoParser.Result result = TodoParser.parse(raw);

        assertTrue(result.isSuccess());
        assertEquals(3, result.items.size());
        assertEquals("第一项", result.items.get(0).getTitle());
        assertEquals("第二项", result.items.get(1).getTitle());
        assertEquals("第三项", result.items.get(2).getTitle());
    }

    @Test
    public void parseHandlesChineseQuotesAndEscapedCharacters() {
        String raw = "{\"todos\":["
                + "{\"title\":\"标题含中文、引号\\\"和反斜杠\\\\路径\"}"
                + "]}";

        TodoParser.Result result = TodoParser.parse(raw);

        assertTrue(result.isSuccess());
        assertEquals(1, result.items.size());
        assertEquals("标题含中文、引号\"和反斜杠\\路径",
                result.items.get(0).getTitle());
    }

    @Test
    public void parseAllowsMissingDate() {
        String raw = "{\"todos\":["
                + "{\"title\":\"没有日期的任务\",\"priority\":\"高\"}"
                + "]}";

        TodoParser.Result result = TodoParser.parse(raw);

        assertTrue(result.isSuccess());
        assertEquals(1, result.items.size());
        assertNull(result.items.get(0).getDate());
        assertEquals("高", result.items.get(0).getPriority());
    }

    @Test
    public void parseAllowsMissingPriority() {
        String raw = "{\"todos\":["
                + "{\"title\":\"没有优先级的任务\",\"date\":\"2026-12-10\"}"
                + "]}";

        TodoParser.Result result = TodoParser.parse(raw);

        assertTrue(result.isSuccess());
        assertEquals(1, result.items.size());
        assertNull(result.items.get(0).getPriority());
        assertEquals("2026-12-10", result.items.get(0).getDate());
    }

    @Test
    public void parseAcceptsEmptyTodosArray() {
        TodoParser.Result result = TodoParser.parse("{\"todos\":[]}");

        assertTrue(result.isSuccess());
        assertEquals(TodoParser.Error.NONE, result.error);
        assertTrue(result.items.isEmpty());
    }

    @Test
    public void parseHandlesNullAndEmptyInput() {
        TodoParser.Result nullResult = TodoParser.parse(null);
        TodoParser.Result emptyResult = TodoParser.parse("");
        TodoParser.Result blankResult = TodoParser.parse("   ");

        assertEquals(TodoParser.Error.EMPTY_RESPONSE, nullResult.error);
        assertEquals(TodoParser.Error.EMPTY_RESPONSE, emptyResult.error);
        assertEquals(TodoParser.Error.EMPTY_RESPONSE, blankResult.error);

        assertFalse(nullResult.isSuccess());
        assertFalse(emptyResult.isSuccess());
    }

    @Test
    public void parseRejectsInvalidJson() {
        TodoParser.Result result = TodoParser.parse("this is not json");

        assertFalse(result.isSuccess());
        assertEquals(TodoParser.Error.INVALID_JSON, result.error);
    }

    @Test
    public void parseRejectsMissingTodosField() {
        TodoParser.Result result = TodoParser.parse("{\"tasks\":[]}");

        assertFalse(result.isSuccess());
        assertEquals(TodoParser.Error.TODOS_MISSING, result.error);
    }

    @Test
    public void parseRejectsTodosThatAreNotArray() {
        TodoParser.Result result = TodoParser.parse("{\"todos\":\"not an array\"}");

        assertFalse(result.isSuccess());
        assertEquals(TodoParser.Error.TODOS_NOT_ARRAY, result.error);
    }
}
