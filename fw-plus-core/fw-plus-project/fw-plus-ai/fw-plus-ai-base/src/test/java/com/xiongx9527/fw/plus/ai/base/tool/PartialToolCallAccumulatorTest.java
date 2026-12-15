package com.xiongx9527.fw.plus.ai.base.tool;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartialToolCallAccumulatorTest {

    @Test
    void accumulatesArgumentsByCallId() {
        PartialToolCallAccumulator accumulator = new PartialToolCallAccumulator();
        accumulator.onPartial("c1", "search", "{\"q\":");
        accumulator.onPartial("c1", null, "\"java\"}");
        accumulator.onPartial("c2", "calc", "{\"x\":1}");

        assertTrue(accumulator.hasPending());
        List<ToolExecutionRequest> result = accumulator.drainComplete();
        assertEquals(2, result.size());
        assertEquals("c1", result.get(0).getId());
        assertEquals("search", result.get(0).getName());
        assertEquals("{\"q\":\"java\"}", result.get(0).getArguments());
        assertEquals("c2", result.get(1).getId());
        assertFalse(accumulator.hasPending());
    }

    @Test
    void completeEventRemovesPendingCall() {
        PartialToolCallAccumulator accumulator = new PartialToolCallAccumulator();
        accumulator.onPartial("c1", "search", "{\"q\":1}");
        accumulator.onComplete(new ToolExecutionRequest("c1", "search", "{\"q\":1}"));

        assertFalse(accumulator.hasPending());
        assertTrue(accumulator.drainComplete().isEmpty());
    }
}
