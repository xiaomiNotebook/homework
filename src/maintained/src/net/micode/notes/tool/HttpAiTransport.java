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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;

import net.micode.notes.tool.AiClient.AiRequest;
import net.micode.notes.tool.AiClient.AiTransport;
import net.micode.notes.tool.AiClient.AiTransportException;
import net.micode.notes.tool.AiClient.Error;

/**
 * 基于 {@link HttpURLConnection} 的 AI 传输层，不引入 OkHttp 等第三方依赖。
 *
 * <p>请求体使用 OpenAI 兼容的 chat/completions 结构；服务端地址和密钥由
 * {@link AiConfig} 在运行期注入，本类不保存任何凭据。
 */
public final class HttpAiTransport implements AiTransport {

    /** 响应体最大读取长度，避免异常服务端无限输出。 */
    private static final int MAX_RESPONSE_CHARS = 200000;

    @Override
    public String request(AiConfig config, AiRequest request) throws AiTransportException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(config.getEndpoint());
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(config.getTimeoutMs());
            connection.setReadTimeout(config.getTimeoutMs());
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            if (config.getApiKey().length() > 0) {
                connection.setRequestProperty("Authorization", "Bearer " + config.getApiKey());
            }
            connection.setDoOutput(true);

            String body = buildRequestBody(config, request);
            OutputStream out = connection.getOutputStream();
            try {
                out.write(body.getBytes("utf-8"));
                out.flush();
            } finally {
                out.close();
            }

            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new AiTransportException(Error.HTTP_ERROR,
                        "AI 服务返回 HTTP " + status);
            }
            return readResponse(connection.getInputStream());
        } catch (SocketTimeoutException e) {
            throw new AiTransportException(Error.TIMEOUT, "AI 服务请求超时", e);
        } catch (IOException e) {
            throw new AiTransportException(Error.NETWORK, "AI 服务网络异常: " + e.getMessage(), e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** 组装 OpenAI 兼容请求体。 */
    private static String buildRequestBody(AiConfig config, AiRequest request) {
        StringBuilder body = new StringBuilder();
        body.append('{');
        body.append("\"model\":").append(Json.quote(config.getModel())).append(',');
        body.append("\"messages\":[");
        if (request.systemPrompt.length() > 0) {
            body.append("{\"role\":\"system\",\"content\":")
                    .append(Json.quote(request.systemPrompt)).append("},");
        }
        body.append("{\"role\":\"user\",\"content\":")
                .append(Json.quote(request.userContent)).append("}");
        body.append("],");
        body.append("\"temperature\":0.2");
        body.append('}');
        return body.toString();
    }

    private static String readResponse(InputStream stream) throws IOException {
        StringBuilder response = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "utf-8"));
        try {
            String line;
            while ((line = reader.readLine()) != null && response.length() < MAX_RESPONSE_CHARS) {
                response.append(line);
            }
        } finally {
            reader.close();
        }
        return response.toString();
    }
}
