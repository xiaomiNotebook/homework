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

/**
 * M03 摘要提示词构造（纯 Java，可单测）。
 *
 * <p>约束模型只输出指定 JSON 结构，避免出现无依据事实；解析失败由
 * {@link SummaryParser} 归一化，不把模型自由文本直接塞进界面。
 */
public final class SummaryPrompts {

    /** 摘要提示词：只依据原文，不补事实。 */
    public static final String SYSTEM_PROMPT =
            "你是便签内容整理助手。只依据用户提供的便签正文，输出严格 JSON 对象，"
            + "不要输出解释、Markdown 或其他文字。字段：summary（字符串，80 字以内，"
            + "概括正文核心内容）、keyPoints（字符串数组，最多 5 条，每条 40 字以内，"
            + "只提取正文明确出现的信息）、keywords（字符串数组，最多 8 个，"
            + "每个 12 字以内，来自正文)。若正文信息不足，宁可留空数组，"
            + "不得编造原文没有的事实、日期或结论。";

    private SummaryPrompts() {
    }

    /** 用便签正文构造用户提示词；正文原样嵌入，由 Json.quote 负责转义。 */
    public static String buildUserPrompt(String content) {
        return "便签正文如下，请按系统要求输出 JSON：\n" + (content == null ? "" : content);
    }
}
