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
 * M03 / M04 共用的公共 AI 请求服务。
 *
 * <p>职责边界：只做“组装请求 → 调用传输层 → 归一化响应/错误”，
 * 不关心摘要或待办的业务语义。成员 3 的 M04 提供自己的提示词后可直接复用
 * {@link #call(AiConfig, AiRequest)}，无需再搭第二套网络层。
 *
 * <p>测试边界：传输层通过 {@link AiTransport} 注入，单元测试用
 * {@link MockAiTransport} 即可覆盖核心逻辑，不依赖真实网络与密钥。
 *
 * <p>本类不依赖 Android，可在 JVM 单元测试中直接使用。
 */
public final class AiClient {

    /** 错误分类，供界面按类型给出确定文案。 */
    public enum Error {
        NONE,
        EMPTY_CONTENT,
        NOT_CONFIGURED,
        TIMEOUT,
        NETWORK,
        HTTP_ERROR,
        INVALID_JSON,
        EMPTY_RESPONSE,
        TRANSPORT_ERROR
    }

    /** 统一请求结构：提示词 + 正文，成员 3 可换成待办提取提示词。 */
    public static final class AiRequest {
        public final String systemPrompt;
        public final String userContent;

        public AiRequest(String systemPrompt, String userContent) {
            this.systemPrompt = systemPrompt == null ? "" : systemPrompt;
            this.userContent = userContent == null ? "" : userContent;
        }
    }

    /** 统一响应结构：成功时 text 为模型返回文本；失败时 error 指明原因。 */
    public static final class AiResponse {
        public final Error error;
        public final String text;
        public final String detail;

        private AiResponse(Error error, String text, String detail) {
            this.error = error;
            this.text = text == null ? "" : text;
            this.detail = detail == null ? "" : detail;
        }

        public static AiResponse success(String text) {
            return new AiResponse(Error.NONE, text, "");
        }

        public static AiResponse failure(Error error, String detail) {
            return new AiResponse(error, "", detail);
        }

        public boolean isSuccess() {
            return error == Error.NONE;
        }
    }

    /** 传输层接口，便于替换为 mock 或自建服务端。 */
    public interface AiTransport {
        /**
         * @return 模型侧原始响应体（JSON 字符串）
         * @throws AiTransportException 传输层统一异常，携带分类与说明
         */
        String request(AiConfig config, AiRequest request) throws AiTransportException;
    }

    /** 传输层异常，把底层异常归一化为 Error 分类。 */
    public static final class AiTransportException extends Exception {
        private final Error error;

        public AiTransportException(Error error, String message) {
            super(message);
            this.error = error;
        }

        public AiTransportException(Error error, String message, Throwable cause) {
            super(message, cause);
            this.error = error;
        }

        public Error getError() {
            return error;
        }
    }

    /** 注入的传输层；null 表示按配置自动选择 mock 或 HTTP。 */
    private final AiTransport transport;

    public AiClient(AiTransport transport) {
        this.transport = transport;
    }

    /** 默认构造：未显式注入时按配置选择传输层。 */
    public AiClient() {
        this(null);
    }

    /**
     * 发起一次 AI 请求。调用方应放在后台线程；本方法为同步阻塞调用。
     *
     * <p>校验顺序：正文为空 → 未配置且非 mock → 传输 → 解析 → 空响应。
     */
    public AiResponse call(AiConfig config, AiRequest request) {
        AiConfig effective = config == null ? AiConfig.mock() : config;
        AiRequest actual = request == null ? new AiRequest("", "") : request;
        if (actual.userContent.trim().length() == 0) {
            return AiResponse.failure(Error.EMPTY_CONTENT, "便签正文为空");
        }
        if (!effective.isMockMode() && effective.getEndpoint().length() == 0) {
            return AiResponse.failure(Error.NOT_CONFIGURED, "未配置 AI 服务端地址");
        }
        AiTransport activeTransport = transport != null ? transport
                : (effective.isMockMode() ? new MockAiTransport() : new HttpAiTransport());
        String raw;
        try {
            raw = activeTransport.request(effective, actual);
        } catch (AiTransportException e) {
            return AiResponse.failure(e.getError(), e.getMessage());
        } catch (Exception e) {
            return AiResponse.failure(Error.TRANSPORT_ERROR, e.getMessage());
        }
        if (raw == null || raw.trim().length() == 0) {
            return AiResponse.failure(Error.EMPTY_RESPONSE, "模型返回为空");
        }
        String text = extractContent(raw);
        if (text == null) {
            return AiResponse.failure(Error.INVALID_JSON, "响应中缺少 content 字段");
        }
        if (text.trim().length() == 0) {
            return AiResponse.failure(Error.EMPTY_RESPONSE, "模型返回内容为空");
        }
        return AiResponse.success(text);
    }

    /**
     * 从响应体提取模型文本。兼容两种协议：
     * 1) OpenAI 风格：任意层级的 "content" 字符串字段；
     * 2) 直接返回业务 JSON（含 summary 等字段）时，把整个响应作为文本。
     */
    private static String extractContent(String raw) {
        String trimmed = raw.trim();
        String content = Json.getString(trimmed, "content");
        if (content != null) {
            return content;
        }
        if (trimmed.startsWith("{") && Json.getString(trimmed, "summary") != null) {
            return trimmed;
        }
        return null;
    }
}
