package com.xiongx9527.fw.plus.ai.base.model;

import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResponseFormatAndTokenTest {

    @Test
    void typedResponseFormatProducesWireMap() {
        assertEquals("json_object", ResponseFormat.json().toWireMap().get("type"));

        Map<String, Object> schemaWire = ResponseFormat.json("{\"type\":\"object\"}").toWireMap();
        assertEquals("json_schema", schemaWire.get("type"));
        assertNotNull(schemaWire.get("json_schema"));
        assertEquals("text", ResponseFormat.text().toWireMap().get("type"));
    }

    @Test
    void requestBuilderAcceptsTypedFormat() {
        LlmRequest request = LlmRequest.builder()
                .addMessage(ChatMessage.user("hi"))
                .responseFormat(ResponseFormat.json())
                .build();
        assertEquals("json_object", request.getResponseFormat().get("type"));
    }

    @Test
    void defaultEstimatorHandlesLatinAndCjk() {
        DefaultTokenCountEstimator estimator = DefaultTokenCountEstimator.getInstance();
        assertEquals(0, estimator.estimate(null));
        assertEquals(1, estimator.estimate("abcd"));
        assertTrue(estimator.estimate("你好世界") >= 4);
    }
}
