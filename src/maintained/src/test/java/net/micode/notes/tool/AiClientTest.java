package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import net.micode.notes.tool.AiClient.AiRequest;
import net.micode.notes.tool.AiClient.AiResponse;
import net.micode.notes.tool.AiClient.AiTransport;
import net.micode.notes.tool.AiClient.AiTransportException;
import net.micode.notes.tool.AiClient.Error;

/**
 * M03 / M04 公共 AI 服务的单元测试：用假传输层覆盖错误归一化和协议解析。
 */
public class AiClientTest {

    private static AiRequest request(String content) {
        return new AiRequest("system", content);
    }

    @Test
    public void emptyContentIsRejectedBeforeTransport() {
        AiResponse response = new AiClient(new MockAiTransport()).call(AiConfig.mock(), request("  "));
        assertEquals(Error.EMPTY_CONTENT, response.error);
    }

    @Test
    public void mockTransportReturnsContentField() {
        AiResponse response = new AiClient(new MockAiTransport()).call(
                AiConfig.mock(), request("明天下午三点开会"));
        assertTrue(response.isSuccess());
        assertTrue(response.text.contains("summary"));
    }

    @Test
    public void missingEndpointWithoutMockIsRejected() {
        AiConfig config = new AiConfig("", "", "default", 1000, false);
        AiResponse response = new AiClient(new MockAiTransport()).call(config, request("正文"));
        assertEquals(Error.NOT_CONFIGURED, response.error);
    }

    @Test
    public void timeoutExceptionIsNormalized() {
        AiTransport transport = new AiTransport() {
            public String request(AiConfig config, AiRequest request) throws AiTransportException {
                throw new AiTransportException(Error.TIMEOUT, "slow");
            }
        };
        AiConfig config = new AiConfig("https://example.test/v1", "", "m", 1000, false);
        assertEquals(Error.TIMEOUT, new AiClient(transport).call(config, request("正文")).error);
    }

    @Test
    public void invalidEnvelopeIsRejected() {
        AiTransport transport = new AiTransport() {
            public String request(AiConfig config, AiRequest request) throws AiTransportException {
                return "{\"unexpected\":1}";
            }
        };
        AiConfig config = new AiConfig("https://example.test/v1", "", "m", 1000, false);
        assertEquals(Error.INVALID_JSON, new AiClient(transport).call(config, request("正文")).error);
    }

    @Test
    public void emptyContentFieldIsRejected() {
        AiTransport transport = new AiTransport() {
            public String request(AiConfig config, AiRequest request) throws AiTransportException {
                return "{\"content\":\"\"}";
            }
        };
        AiConfig config = new AiConfig("https://example.test/v1", "", "m", 1000, false);
        assertEquals(Error.EMPTY_RESPONSE, new AiClient(transport).call(config, request("正文")).error);
    }
}
