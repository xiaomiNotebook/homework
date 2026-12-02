package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Properties;

import org.junit.Test;

import net.micode.notes.tool.AiClient.Error;
import net.micode.notes.tool.AiSummaryController.Result;

/**
 * M03 摘要业务编排与配置的单元测试：完整链路使用 mock 传输层。
 */
public class AiSummaryControllerTest {

    @Test
    public void summarizeWithMockTransportProducesThreeSections() {
        Result result = new AiSummaryController(new MockAiTransport())
                .summarize(AiConfig.mock(), "会议记录：确认下周三发布");
        assertTrue(result.isSuccess());
        assertTrue(result.summary.summary.length() > 0);
        assertEquals(2, result.summary.keyPoints.size());
        assertEquals(3, result.summary.keywords.size());
    }

    @Test
    public void summarizeWithEmptyContentFails() {
        Result result = new AiSummaryController(new MockAiTransport())
                .summarize(AiConfig.mock(), "");
        assertEquals(Error.EMPTY_CONTENT, result.error);
    }

    @Test
    public void configFromPropertiesUsesDefaultsAndTimeout() {
        Properties properties = new Properties();
        properties.setProperty("ai.endpoint", "https://example.test/v1/chat");
        properties.setProperty("ai.timeout.ms", "8000");
        AiConfig config = AiConfig.fromProperties(properties);
        assertEquals("https://example.test/v1/chat", config.getEndpoint());
        assertEquals(8000, config.getTimeoutMs());
        assertTrue(!config.isMockMode());
        assertEquals("default", config.getModel());
    }

    @Test
    public void configWithoutEndpointFallsBackToMock() {
        AiConfig config = AiConfig.fromProperties(new Properties());
        assertTrue(config.isMockMode());
    }
}
