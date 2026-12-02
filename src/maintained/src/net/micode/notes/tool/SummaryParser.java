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
 * M03 摘要结果解析器（纯 Java，可单测）。
 *
 * <p>把模型返回的 JSON 文本解析为摘要、重点、关键词三段；对空值、缺字段、
 * 超长、条数超限做收敛，保证界面展示稳定，且不把模型自由文本原样透传。
 */
public final class SummaryParser {

    /** 摘要结果：三段内容均保证非 null。 */
    public static final class Summary {
        public final String summary;
        public final List<String> keyPoints;
        public final List<String> keywords;

        Summary(String summary, List<String> keyPoints, List<String> keywords) {
            this.summary = summary;
            this.keyPoints = keyPoints;
            this.keywords = keywords;
        }

        public boolean isEmpty() {
            return summary.length() == 0 && keyPoints.isEmpty() && keywords.isEmpty();
        }
    }

    private static final int MAX_SUMMARY_CHARS = 160;

    private static final int MAX_POINT_CHARS = 80;

    private static final int MAX_KEYWORD_CHARS = 24;

    private static final int MAX_POINTS = 5;

    private static final int MAX_KEYWORDS = 8;

    private SummaryParser() {
    }

    /**
     * 解析模型文本；即使输入为空或格式错误也返回非 null 的空结果，由调用方决定提示。
     */
    public static Summary parse(String raw) {
        List<String> emptyPoints = new ArrayList<String>();
        List<String> emptyKeywords = new ArrayList<String>();
        if (raw == null || raw.trim().length() == 0) {
            return new Summary("", emptyPoints, emptyKeywords);
        }
        String text = stripCodeFence(raw.trim());
        String summary = clip(Json.getString(text, "summary"), MAX_SUMMARY_CHARS);
        List<String> rawPoints = Json.getStringArray(text, "keyPoints");
        List<String> rawKeywords = Json.getStringArray(text, "keywords");
        return new Summary(summary,
                clipList(rawPoints, MAX_POINTS, MAX_POINT_CHARS),
                clipList(rawKeywords, MAX_KEYWORDS, MAX_KEYWORD_CHARS));
    }

    /** 去掉模型常见的 ```json ... ``` 包裹，避免 Json 工具读到换行前缀。 */
    private static String stripCodeFence(String text) {
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline >= 0 && firstNewline < text.length() - 1) {
                String body = text.substring(firstNewline + 1);
                int fence = body.lastIndexOf("```");
                if (fence >= 0) {
                    return body.substring(0, fence).trim();
                }
            }
        }
        return text;
    }

    private static List<String> clipList(List<String> values, int maxCount, int maxChars) {
        List<String> result = new ArrayList<String>();
        if (values == null) {
            return result;
        }
        for (String value : values) {
            if (result.size() >= maxCount) {
                break;
            }
            String item = clip(value, maxChars);
            if (item.length() > 0) {
                result.add(item);
            }
        }
        return result;
    }

    private static String clip(String value, int maxChars) {
        if (value == null) {
            return "";
        }
        String text = value.trim();
        return text.length() <= maxChars ? text : text.substring(0, maxChars);
    }
}
