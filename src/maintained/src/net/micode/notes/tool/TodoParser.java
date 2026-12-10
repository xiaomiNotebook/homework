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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * M04 的待办响应解析器。
 *
 * <p>职责边界：把 AI 返回的原始文本转换成 {@link TodoItem} 列表，并做字段校验；
 * 不发起网络请求、不读取配置。解析只依赖 org.json，JVM 单元测试需先为测试源集提供
 * org.json 实现（工程当前尚未配置）。
 *
 * <p>解析约定：模型只输出一个 JSON 对象，外层键为 {@link #FIELD_TODOS}，数组元素包含
 * {@link #FIELD_TITLE}、{@link #FIELD_DATE}、{@link #FIELD_PRIORITY}。日期和优先级为空
 * 字符串时归一化为 null（表示“未指定”），解析器不补全、不推测原文没有的内容。
 *
 * <p>错误边界：解析失败通过 {@link Result#error} 返回，不向上抛异常，避免界面因模型返回
 * 异常而崩溃；单条数据不合法只跳过该条，不影响整批结果。
 *
 * <p>格式容错：兼容模型把 JSON 包在 Markdown 代码围栏（如 ```json ... ```）里，也兼容
 * 围栏外带少量说明文字的情况，解析前统一截取最外层的 JSON 对象。
 */
public final class TodoParser {

    /** JSON 外层键：待办数组。 */
    public static final String FIELD_TODOS = "todos";

    /** 单条待办的任务标题字段。 */
    public static final String FIELD_TITLE = "title";

    /** 单条待办的日期字段。 */
    public static final String FIELD_DATE = "date";

    /** 单条待办的优先级字段。 */
    public static final String FIELD_PRIORITY = "priority";

    /**
     * 解析结果状态。
     *
     * <p>{@link #NONE} 表示解析成功，此时 {@link Result#items} 可能为空，表示“没有提取到
     * 待办事项”，属于正常结果而不是错误。
     */
    public enum Error {
        /** 解析成功。 */
        NONE,
        /** 原始文本为 null、空串或纯空白。 */
        EMPTY_RESPONSE,
        /** 文本不是合法 JSON 对象。 */
        INVALID_JSON,
        /** JSON 对象里没有 todos 字段。 */
        TODOS_MISSING,
        /** todos 字段存在但不是数组。 */
        TODOS_NOT_ARRAY
    }

    /** 解析结果：错误状态 + 待办列表，两者一起返回，调用方不需要再判空列表的含义。 */
    public static final class Result {
        /** 解析状态，成功时为 {@link Error#NONE}。 */
        public final Error error;

        /** 解析出的待办列表；解析失败时为空列表，不会为 null。 */
        public final List<TodoItem> items;

        private Result(Error error, List<TodoItem> items) {
            this.error = error;
            this.items = items;
        }

        public boolean isSuccess() {
            return error == Error.NONE;
        }
    }

    private TodoParser() {
    }

    /**
     * 把 AI 返回的原始文本解析成待办列表。
     *
     * <p>任何异常输入都通过 {@link Result#error} 返回，不抛出异常；有效条目保持原始顺序，
     * 不做去重。
     *
     * @param rawResponse 模型返回的原始文本，可能为 null
     * @return 解析状态与待办列表
     */
    public static Result parse(String rawResponse) {
        if (rawResponse == null || rawResponse.trim().length() == 0) {
            return failure(Error.EMPTY_RESPONSE);
        }
        String json = extractJsonObject(rawResponse);
        if (json == null) {
            return failure(Error.INVALID_JSON);
        }
        JSONObject root;
        try {
            root = new JSONObject(json);
        } catch (JSONException e) {
            return failure(Error.INVALID_JSON);
        }
        if (!root.has(FIELD_TODOS)) {
            return failure(Error.TODOS_MISSING);
        }
        JSONArray array = root.optJSONArray(FIELD_TODOS);
        if (array == null) {
            return failure(Error.TODOS_NOT_ARRAY);
        }

        List<TodoItem> items = new ArrayList<TodoItem>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) {
                continue;
            }
            Object titleValue = object.opt(FIELD_TITLE);
            if (!(titleValue instanceof String)) {
                continue;
            }
            String title = ((String) titleValue).trim();
            if (title.length() == 0) {
                continue;
            }
            TodoItem item = new TodoItem(title);
            item.setDate(asTextOrNull(object.opt(FIELD_DATE)));
            item.setPriority(asTextOrNull(object.opt(FIELD_PRIORITY)));
            items.add(item);
        }
        return new Result(Error.NONE, items);
    }

    /**
     * 校验单条待办是否有效：标题去空白后必须非空。
     *
     * <p>日期和优先级可以为 null，表示原文未明确写出，不算无效。
     */
    public static boolean isValid(TodoItem item) {
        return item != null && item.getTitle() != null && item.getTitle().trim().length() > 0;
    }

    /**
     * 去掉 Markdown 代码围栏与围栏外文字，截取最外层的 JSON 对象。
     *
     * <p>找不到完整的“{...}”时返回 null，由调用方按 {@link Error#EMPTY_RESPONSE} 或
     * {@link Error#INVALID_JSON} 处理。
     */
    private static String extractJsonObject(String rawResponse) {
        if (rawResponse == null) {
            return null;
        }
        String text = rawResponse.trim();
        if (text.startsWith("```")) {
            int start = 3;
            // 跳过围栏后的语言标记（如 json），直到换行或对象起始。
            while (start < text.length() && text.charAt(start) != '\n'
                    && text.charAt(start) != '{') {
                start++;
            }
            if (start < text.length() && text.charAt(start) == '\n') {
                start++;
            }
            text = text.substring(start).trim();
        }
        if (text.endsWith("```")) {
            text = text.substring(0, text.length() - 3).trim();
        }
        int start = text.indexOf('{');
        if (start < 0) {
            return null;
        }
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        int end = -1;
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                // 字符串内部的大括号不参与结构计数，只处理转义与收尾引号。
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (c == '"') {
                inString = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    end = i;
                    break;
                }
            }
        }
        if (end < 0) {
            return null;
        }
        // 第一个对象闭合后如果又出现新的左大括号，说明存在多个独立对象，无法判断该用哪一个。
        if (text.indexOf('{', end + 1) >= 0) {
            return null;
        }
        return text.substring(start, end + 1);
    }

    /**
     * 只有 JSON 字符串才作为日期/优先级；数字、对象、null 等一律视为“未指定”。
     */
    private static String asTextOrNull(Object value) {
        if (!(value instanceof String)) {
            return null;
        }
        String text = ((String) value).trim();
        return text.length() == 0 ? null : text;
    }

    private static Result failure(Error error) {
        return new Result(error, new ArrayList<TodoItem>());
    }
}
