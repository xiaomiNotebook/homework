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
import net.micode.notes.tool.AiClient.AiTransportException;

/**
 * M04 专用的离线 AI 传输层，返回一份待办提取样例。
 *
 * <p>为什么不用公共的 {@link MockAiTransport}：它固定返回 M03 的摘要结构，M04 的解析器会判为
 * 格式错误。这里按公共服务的约定返回 content 信封，内层才是待办 JSON，因此仍然完整经过
 * {@code AiClient.extractContent()} 与 {@link TodoParser}，不绕过真实链路。
 *
 * <p>样例覆盖三种情况：日期和优先级齐全、只有优先级没有日期、日期和优先级都缺失，便于验证
 * “未指定”的展示与解析。
 */
public final class MockTodoTransport implements AiClient.AiTransport {

    /** 内层待办 JSON：字段名与 TodoParser 的 FIELD_* 常量一致。 */
    private static final String MOCK_TODOS_JSON = "{\"todos\":["
            + "{\"title\":\"完成课程作业\",\"date\":\"2026-12-05\",\"priority\":\"高\"},"
            + "{\"title\":\"整理本周会议纪要\",\"date\":\"\",\"priority\":\"中\"},"
            + "{\"title\":\"购买打印纸\",\"date\":\"\",\"priority\":\"\"}]}";

    /**
     * 直接返回固定的待办样例，不发起网络请求。
     *
     * <p>内层 JSON 必须用 {@link Json#quote(String)} 转义后再拼进 content，否则引号会破坏外层
     * 结构，{@code extractContent()} 取到的文本将被截断。
     */
    @Override
    public String request(AiConfig config, AiRequest request) throws AiTransportException {
        return "{\"content\":" + Json.quote(MOCK_TODOS_JSON) + "}";
    }
}
