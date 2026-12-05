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

import net.micode.notes.tool.AiClient.AiRequest;
import net.micode.notes.tool.AiClient.AiTransport;
import net.micode.notes.tool.AiClient.AiTransportException;

/**
 * 本地模拟响应传输层：不访问网络、不需要密钥。
 *
 * <p>用途：单元测试与无配置环境下的可运行演示。返回固定结构的 JSON 响应，
 * 外层遵循 AiClient 约定的 content 字段，内层为摘要提示词要求的结构。
 * 内容全部来自输入正文的前若干字符，不编造事实。
 */
public final class MockAiTransport implements AiTransport {

    @Override
    public String request(AiConfig config, AiRequest request) throws AiTransportException {
        String content = request.userContent == null ? "" : request.userContent;
        String preview = content.length() <= 60 ? content : content.substring(0, 60) + "…";
        String inner = "{\"summary\":" + Json.quote("本地模拟摘要：" + preview)
                + ",\"keyPoints\":[\"来自便签正文的要点一\",\"来自便签正文的要点二\"]"
                + ",\"keywords\":[\"模拟\",\"便签\",\"摘要\"]}";
        return "{\"content\":" + Json.quote(inner) + "}";
    }
}
