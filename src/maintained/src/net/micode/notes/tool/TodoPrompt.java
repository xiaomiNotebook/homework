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
 * M04 专用的待办提取提示词。
 *
 * <p>职责边界：只负责“系统提示词 + 用户正文”的拼装，不发起请求、不解析响应。
 * 请求由成员 2 的公共 AI 服务（{@code AiClient}）发出，响应交给 {@link TodoParser}。
 *
 * <p>格式约定：要求模型只输出一个 JSON 对象，字段名与 {@link TodoParser} 中的 FIELD_* 常量
 * 一致；日期与优先级只有在原文明确出现时才填写，否则留空字符串，由解析器归一化为 null。
 *
 * <p>注意：当前提示词为 v0 草案，字段名和 JSON 外层结构还需与成员 2 的公共 AI 服务对齐，
 * 对齐前不要改动 {@code AiClient}。
 */
public final class TodoPrompt {

    /** 系统提示词 v0：限定输出结构，并明确禁止编造日期与优先级。 */
    public static final String SYSTEM_PROMPT = "你是一个待办事项提取助手。"
            + "请只提取用户便签中明确写出的待办事项，不要补全、不要推测。"
            + "只输出一个 JSON 对象，格式为："
            + "{\"" + TodoParser.FIELD_TODOS + "\":[{\""
            + TodoParser.FIELD_TITLE + "\":\"任务内容\",\""
            + TodoParser.FIELD_DATE + "\":\"原文明确出现的日期，否则为空字符串\",\""
            + TodoParser.FIELD_PRIORITY + "\":\"原文明确出现的优先级，否则为空字符串\"}]}。"
            + "不要输出 JSON 以外的任何文字。";

    private TodoPrompt() {
    }

    /**
     * 把便签正文包装成用户消息。
     *
     * <p>空正文返回空串，由调用方在发请求前拦截，避免把空内容发送到模型服务。
     */
    public static String buildUserPrompt(String noteContent) {
        if (noteContent == null) {
            return "";
        }
        return noteContent.trim();
    }
}
