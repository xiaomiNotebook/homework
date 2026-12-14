/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.micode.notes.tool;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M07（结构化便签模板中心）的模板仓库。
 *
 * <p>职责：</p>
 * <ul>
 *   <li>提供 6 个内置模板（会议纪要/学习笔记/每日计划/实验记录/消费记录/个人日记）；</li>
 *   <li>管理用户自定义模板的增、改、删；</li>
 *   <li>把自定义模板序列化为字符串（行式键值），交给调用方持久化（本类不直接读写
 *       SharedPreferences，从而核心逻辑可在纯 JVM 下单测）。</li>
 * </ul>
 *
 * <p>内置模板只读：任何对内置模板名的修改/删除请求都被拒绝。</p>
 *
 * <p>序列化格式（刻意不用 org.json，避免纯 JVM 单测依赖 Android stub）：
 * 每条模板一行，行内用 {@code \u0001} 分隔 name 与 body，多条模板间用 {@code \u0002}
 * 分隔；name/body 中的换行与控制符在写入时转义、读出时还原。</p>
 */
public final class TemplateStore {

    private static final char SEP_FIELD = '\u0001';
    private static final char SEP_RECORD = '\u0002';

    private final Map<String, NoteTemplate> mTemplates = new LinkedHashMap<String, NoteTemplate>();

    public TemplateStore() {
        // 6 个内置模板，按固定顺序排列
        addBuiltIn("会议纪要",
                "# 会议纪要\n\n## 会议信息\n- 时间：\n- 地点：\n- 参会人：\n\n## 议题\n1. \n\n## 结论\n- \n\n## 待办\n- [ ] 负责人 / 截止日期");
        addBuiltIn("学习笔记",
                "# 学习笔记\n\n## 主题\n\n## 要点\n1. \n2. \n\n## 疑问\n- \n\n## 复习清单\n- [ ] ");
        addBuiltIn("每日计划",
                "# 每日计划\n日期：\n\n## 今日三件事\n1. \n2. \n3. \n\n## 待办\n- [ ] \n\n## 反思\n- ");
        addBuiltIn("实验记录",
                "# 实验记录\n\n## 实验目的\n\n## 器材与环境\n\n## 步骤\n1. \n\n## 数据与现象\n\n## 结论\n\n## 疑问");
        addBuiltIn("消费记录",
                "# 消费记录\n日期：\n\n| 项目 | 金额 | 备注 |\n|---|---|---|\n|  |  |  |\n\n**合计：** ");
        addBuiltIn("个人日记",
                "# 日记\n日期：    天气：\n\n## 今天发生了什么\n\n## 心情\n\n## 明天想做\n- ");
    }

    private void addBuiltIn(String name, String body) {
        mTemplates.put(name, new NoteTemplate(name, body, true));
    }

    /** 返回全部模板（内置在前、自定义在后），顺序与添加顺序一致。 */
    public List<NoteTemplate> getAll() {
        return new ArrayList<NoteTemplate>(mTemplates.values());
    }

    public NoteTemplate get(String name) {
        return mTemplates.get(name);
    }

    public boolean isBuiltIn(String name) {
        NoteTemplate t = mTemplates.get(name);
        return t != null && t.builtIn;
    }

    /**
     * 新增或更新自定义模板。
     *
     * @return true 成功；false 表示该名字是内置模板（只读），未修改
     */
    public boolean saveCustom(String name, String body) {
        if (isBuiltIn(name)) {
            return false;
        }
        mTemplates.put(name, new NoteTemplate(name, body, false));
        return true;
    }

    /**
     * 删除自定义模板。
     *
     * @return true 删除成功；false 表示内置模板或不存在，未删除
     */
    public boolean delete(String name) {
        NoteTemplate t = mTemplates.get(name);
        if (t == null || t.builtIn) {
            return false;
        }
        mTemplates.remove(name);
        return true;
    }

    /** 把所有自定义模板序列化为字符串（内置模板不序列化，它们由代码内置）。 */
    public String serializeCustom() {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (NoteTemplate t : mTemplates.values()) {
            if (!t.builtIn) {
                if (!first) {
                    sb.append(SEP_RECORD);
                }
                sb.append(escape(t.name)).append(SEP_FIELD).append(escape(t.body));
                first = false;
            }
        }
        return sb.toString();
    }

    /**
     * 从 {@link #serializeCustom()} 产生的字符串恢复自定义模板。
     * 解析失败（null/空）时静默忽略，只恢复能解析的部分。
     */
    public void loadCustom(String data) {
        if (data == null || data.length() == 0) {
            return;
        }
        String[] records = data.split(String.valueOf(SEP_RECORD));
        for (String record : records) {
            int idx = record.indexOf(SEP_FIELD);
            if (idx <= 0) {
                continue;
            }
            String name = unescape(record.substring(0, idx));
            String body = unescape(record.substring(idx + 1));
            if (name.length() > 0 && !isBuiltIn(name)) {
                mTemplates.put(name, new NoteTemplate(name, body, false));
            }
        }
    }

    // 把换行/分隔符转义，避免破坏行式格式
    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static String unescape(String s) {
        StringBuilder sb = new StringBuilder();
        boolean escaped = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (escaped) {
                if (c == 'n') {
                    sb.append('\n');
                } else if (c == 'r') {
                    sb.append('\r');
                } else {
                    sb.append(c); // 未知转义，原样保留
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
