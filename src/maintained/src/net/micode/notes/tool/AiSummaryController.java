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
import net.micode.notes.tool.AiClient.AiResponse;

/**
 * M03 摘要业务编排：组合提示词、公共 AI 服务与解析器。
 *
 * <p>本类不依赖 Android，单元测试可注入 {@link MockAiTransport} 覆盖完整链路。
 */
public final class AiSummaryController {

    private final AiClient client;

    public AiSummaryController(AiClient.AiTransport transport) {
        client = new AiClient(transport);
    }

    public AiSummaryController() {
        this(null);
    }

    /** 执行一次摘要；成功返回解析后的三段结果，失败返回原因。 */
    public Result summarize(AiConfig config, String noteContent) {
        if (noteContent == null || noteContent.trim().length() == 0) {
            return Result.failure(net.micode.notes.tool.AiClient.Error.EMPTY_CONTENT, "便签正文为空");
        }
        AiResponse response = client.call(config,
                new AiRequest(SummaryPrompts.SYSTEM_PROMPT,
                        SummaryPrompts.buildUserPrompt(noteContent)));
        if (!response.isSuccess()) {
            return Result.failure(response.error, response.detail);
        }
        SummaryParser.Summary parsed = SummaryParser.parse(response.text);
        if (parsed.isEmpty()) {
            return Result.failure(AiClient.Error.INVALID_JSON, "摘要结果为空");
        }
        return Result.success(parsed);
    }

    /** 摘要业务结果，供界面直接消费。 */
    public static final class Result {
        public final AiClient.Error error;
        public final String detail;
        public final SummaryParser.Summary summary;

        private Result(AiClient.Error error, String detail, SummaryParser.Summary summary) {
            this.error = error;
            this.detail = detail == null ? "" : detail;
            this.summary = summary;
        }

        public static Result success(SummaryParser.Summary summary) {
            return new Result(AiClient.Error.NONE, "", summary);
        }

        public static Result failure(AiClient.Error error, String detail) {
            return new Result(error, detail, null);
        }

        public boolean isSuccess() {
            return error == AiClient.Error.NONE && summary != null;
        }
    }
}
