package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * M07：{@link TemplateStore} 纯 JVM 单测。
 * 覆盖 6 内置模板、自定义增改删、内置只读、JSON 往返。
 */
public class TemplateStoreTest {

    @Test
    public void builtInTemplates_sixAndReadOnly() {
        TemplateStore store = new TemplateStore();
        List<NoteTemplate> all = store.getAll();
        // 恰好 6 个内置模板
        int builtIn = 0;
        for (NoteTemplate t : all) {
            if (t.builtIn) {
                builtIn++;
            }
        }
        assertEquals(6, builtIn);

        // 内置模板不可删除
        assertTrue(store.isBuiltIn("会议纪要"));
        assertFalse(store.delete("会议纪要"));
        // 内置模板不可覆盖
        assertFalse(store.saveCustom("会议纪要", "改了"));
        // 原内容未被改
        assertTrue(store.get("会议纪要").body.contains("会议信息"));
    }

    @Test
    public void customTemplate_addEditDelete() {
        TemplateStore store = new TemplateStore();
        assertTrue(store.saveCustom("读书笔记", "# 读书笔记\n\n## 书名\n"));
        assertNotNull(store.get("读书笔记"));
        assertFalse(store.get("读书笔记").builtIn);

        // 编辑（覆盖同名自定义）
        assertTrue(store.saveCustom("读书笔记", "# 读书笔记 v2\n"));
        assertEquals("# 读书笔记 v2\n", store.get("读书笔记").body);

        // 删除
        assertTrue(store.delete("读书笔记"));
        assertNull(store.get("读书笔记"));
        assertFalse(store.delete("不存在的名字"));
    }

    @Test
    public void customTemplate_serializeRoundTrip() {
        TemplateStore store = new TemplateStore();
        store.saveCustom("食谱", "# 食谱\n## 食材\n");
        String json = store.serializeCustom();
        assertTrue(json.contains("食谱"));

        // 恢复到新 store
        TemplateStore restored = new TemplateStore();
        restored.loadCustom(json);
        assertNotNull(restored.get("食谱"));
        assertEquals("# 食谱\n## 食材\n", restored.get("食谱").body);
        // 内置模板依然在
        assertEquals(6, countBuiltIn(restored));
    }

    @Test
    public void loadCustom_nullOrCorrupt_isSafe() {
        TemplateStore store = new TemplateStore();
        store.loadCustom(null);
        store.loadCustom("");
        store.loadCustom("this-is-not-json{{{");
        // 解析失败不崩，内置模板不受影响
        assertEquals(6, countBuiltIn(store));
    }

    @Test
    public void serializeCustom_onlyCustom_notBuiltIn() {
        TemplateStore store = new TemplateStore();
        String data = store.serializeCustom();
        assertEquals("", data); // 只有内置模板时，自定义序列化为空串
    }

    private int countBuiltIn(TemplateStore store) {
        int n = 0;
        for (NoteTemplate t : store.getAll()) {
            if (t.builtIn) {
                n++;
            }
        }
        return n;
    }
}
