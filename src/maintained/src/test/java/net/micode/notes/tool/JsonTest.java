package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;

import org.junit.Test;

/**
 * M03 公共 JSON 工具的单元测试：覆盖转义、字段读取与非法输入。
 */
public class JsonTest {

    @Test
    public void quoteEscapesQuotesAndNewlines() {
        assertEquals("\"a\\\"b\\nc\"", Json.quote("a\"b\nc"));
    }

    @Test
    public void getStringReadsEscapedValue() {
        String json = "{\"content\":\"line1\\nline2\",\"other\":1}";
        assertEquals("line1\nline2", Json.getString(json, "content"));
    }

    @Test
    public void getStringReturnsNullForMissingOrWrongType() {
        assertNull(Json.getString("{\"a\":1}", "a"));
        assertNull(Json.getString("{\"a\":\"x\"}", "b"));
        assertNull(Json.getString(null, "a"));
    }

    @Test
    public void getStringArrayReadsAllItems() {
        List<String> values = Json.getStringArray(
                "{\"keywords\":[\"甲\",\"乙\\n丙\"],\"n\":2}", "keywords");
        assertEquals(2, values.size());
        assertEquals("甲", values.get(0));
        assertEquals("乙\n丙", values.get(1));
    }

    @Test
    public void getStringArrayHandlesEmptyAndInvalid() {
        assertEquals(0, Json.getStringArray("{\"a\":[]}", "a").size());
        assertNull(Json.getStringArray("{\"a\":[1,2]}", "a"));
        assertNull(Json.getStringArray("{\"a\":\"x\"}", "a"));
    }
}
