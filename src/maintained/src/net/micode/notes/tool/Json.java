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
import java.util.List;

/**
 * M03 共用的极简 JSON 工具，只覆盖 AI 服务需要的三类操作：
 * 字符串转义、读取字符串字段、读取字符串数组字段。
 *
 * <p>设计取舍：本项目不引入 Gson/Jackson，避免为两项 AI 功能增加重量级依赖；
 * 模型输出被约束为 flats 对象（字符串 + 字符串数组），因此不需要完整 JSON 解析器。
 * 本类不依赖 Android，可在 JVM 单元测试中直接使用。
 */
public final class Json {

    private Json() {
    }

    /** 把字符串转义为可放入 JSON 引号内的内容。 */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '/':
                    out.append("\\/");
                    break;
                case '\b':
                    out.append("\\b");
                    break;
                case '\f':
                    out.append("\\f");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                    break;
            }
        }
        return out.toString();
    }

    /** 返回带引号的 JSON 字符串。 */
    public static String quote(String value) {
        return "\"" + escape(value) + "\"";
    }

    /**
     * 读取第一个匹配的顶层字符串字段。字段缺失、类型不是字符串或转义非法时返回 null。
     */
    public static String getString(String json, String key) {
        if (json == null || key == null) {
            return null;
        }
        String marker = "\"" + key + "\"";
        int keyIndex = json.indexOf(marker);
        if (keyIndex < 0) {
            return null;
        }
        int valueStart = skipToValue(json, keyIndex + marker.length());
        if (valueStart < 0 || json.charAt(valueStart) != '"') {
            return null;
        }
        int[] end = new int[1];
        return readString(json, valueStart, end);
    }

    /**
     * 读取第一个匹配的字符串数组字段。字段缺失或不是字符串数组时返回 null；
     * 空数组返回空列表。
     */
    public static List<String> getStringArray(String json, String key) {
        if (json == null || key == null) {
            return null;
        }
        String marker = "\"" + key + "\"";
        int keyIndex = json.indexOf(marker);
        if (keyIndex < 0) {
            return null;
        }
        int valueStart = skipToValue(json, keyIndex + marker.length());
        if (valueStart < 0 || json.charAt(valueStart) != '[') {
            return null;
        }
        List<String> result = new ArrayList<String>();
        int i = valueStart + 1;
        while (i < json.length()) {
            i = skipWhitespaceAndComma(json, i);
            if (i >= json.length()) {
                return null;
            }
            char c = json.charAt(i);
            if (c == ']') {
                return result;
            }
            if (c != '"') {
                return null;
            }
            int[] end = new int[1];
            String item = readString(json, i, end);
            if (item == null) {
                return null;
            }
            result.add(item);
            i = end[0];
        }
        return null;
    }

    private static int skipToValue(String json, int from) {
        int i = skipWhitespaceAndComma(json, from);
        if (i >= json.length() || json.charAt(i) != ':') {
            return -1;
        }
        return skipWhitespaceAndComma(json, i + 1);
    }

    private static int skipWhitespaceAndComma(String json, int from) {
        int i = from;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == ',') {
                i++;
            } else {
                break;
            }
        }
        return i;
    }

    /** 从起始引号开始读取一个 JSON 字符串，end[0] 返回结束引号之后的位置。 */
    private static String readString(String json, int quoteIndex, int[] end) {
        StringBuilder out = new StringBuilder();
        int i = quoteIndex + 1;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '"') {
                end[0] = i + 1;
                return out.toString();
            }
            if (c != '\\') {
                out.append(c);
                i++;
                continue;
            }
            i++;
            if (i >= json.length()) {
                return null;
            }
            char escaped = json.charAt(i++);
            switch (escaped) {
                case '"':
                case '\\':
                case '/':
                    out.append(escaped);
                    break;
                case 'b':
                    out.append('\b');
                    break;
                case 'f':
                    out.append('\f');
                    break;
                case 'n':
                    out.append('\n');
                    break;
                case 'r':
                    out.append('\r');
                    break;
                case 't':
                    out.append('\t');
                    break;
                case 'u':
                    if (i + 4 > json.length()) {
                        return null;
                    }
                    try {
                        out.append((char) Integer.parseInt(json.substring(i, i + 4), 16));
                    } catch (NumberFormatException e) {
                        return null;
                    }
                    i += 4;
                    break;
                default:
                    return null;
            }
        }
        return null;
    }
}
