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

import java.util.Properties;

/**
 * M03 / M04 共用的 AI 服务配置。
 *
 * <p>安全约定：endpoint、apiKey 一律来自运行期本地配置，不在代码中写死，
 * 也不放进仓库。配置由 {@link AiSettings} 从应用私有目录读取；未配置时
 * 自动进入 mock 模式，使核心逻辑与演示可在无网络、无密钥时运行。
 *
 * <p>本类不依赖 Android，可在 JVM 单元测试中直接使用。
 */
public final class AiConfig {

    /** 默认请求超时（毫秒）。 */
    public static final int DEFAULT_TIMEOUT_MS = 15000;

    private final String endpoint;

    private final String apiKey;

    private final String model;

    private final int timeoutMs;

    private final boolean mockMode;

    public AiConfig(String endpoint, String apiKey, String model, int timeoutMs,
            boolean mockMode) {
        this.endpoint = endpoint == null ? "" : endpoint.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null || model.trim().length() == 0 ? "default" : model.trim();
        this.timeoutMs = timeoutMs > 0 ? timeoutMs : DEFAULT_TIMEOUT_MS;
        this.mockMode = mockMode;
    }

    /** 从 Properties 构造；缺少键时使用安全默认值。 */
    public static AiConfig fromProperties(Properties properties) {
        if (properties == null) {
            return mock();
        }
        String endpoint = properties.getProperty("ai.endpoint", "");
        String apiKey = properties.getProperty("ai.api.key", "");
        String model = properties.getProperty("ai.model", "default");
        int timeout = DEFAULT_TIMEOUT_MS;
        try {
            String value = properties.getProperty("ai.timeout.ms");
            if (value != null && value.trim().length() > 0) {
                int parsed = Integer.parseInt(value.trim());
                if (parsed > 0) {
                    timeout = parsed;
                }
            }
        } catch (NumberFormatException ignored) {
            // 非法数字回落到默认超时，不让配置错误导致崩溃
        }
        boolean mock = Boolean.parseBoolean(properties.getProperty("ai.mock", "false"))
                || endpoint.trim().length() == 0;
        return new AiConfig(endpoint, apiKey, model, timeout, mock);
    }

    /** 无配置时的安全实例：只走模拟响应。 */
    public static AiConfig mock() {
        return new AiConfig("", "", "default", DEFAULT_TIMEOUT_MS, true);
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getModel() {
        return model;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public boolean isMockMode() {
        return mockMode;
    }
}
