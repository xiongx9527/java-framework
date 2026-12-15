package com.xiongx9527.fw.plus.ai.base.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.xiongx9527.fw.plus.ai.base.guard.GuardrailException;
import com.xiongx9527.fw.plus.ai.base.guard.GuardrailResult;
import com.xiongx9527.fw.plus.ai.base.guard.GuardedLlmPort;
import com.xiongx9527.fw.plus.ai.base.guard.InputGuardrail;
import com.xiongx9527.fw.plus.ai.base.guard.OutputGuardrail;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class LlmRuntimeEnhancementsTest {

    private static class FixedPort extends AbstractLlmPort {
        @Override
        protected void doStream(LlmRequest request, LlmStreamHandler handler) {
            handler.onToken("ok", null);
            handler.onComplete();
        }
    }

    @Test
    void completeAsyncReturnsResponse() throws Exception {
        assertEquals("ok", new FixedPort()
                .completeAsync(LlmRequest.systemUser("s", "hi")).get().getContent());
    }

    @Test
    void withListenersDeliversPortLevelEvents() {
        final List<String> events = new ArrayList<String>();
        LlmListener listener = new LlmListener() {
            @Override
            public void onRequest(LlmRequest request) {
                events.add("request");
            }

            @Override
            public void onComplete() {
                events.add("complete");
            }
        };
        LlmPort port = new FixedPort().withListeners(Collections.singletonList(listener));

        port.complete(LlmRequest.systemUser("s", "hi"));

        assertTrue(events.contains("request"));
        assertTrue(events.contains("complete"));
    }

    @Test
    void cancelSilencesAllSubsequentCallbacks() {
        final StreamingHandle handle = new StreamingHandle() {
            private boolean cancelled;

            @Override
            public void cancel() {
                cancelled = true;
            }

            @Override
            public boolean isCancelled() {
                return cancelled;
            }
        };
        final List<String> events = new ArrayList<String>();
        AbstractLlmPort port = new AbstractLlmPort() {
            @Override
            protected void doStream(LlmRequest request, LlmStreamHandler handler) {
                handler.onStreamingHandle(handle);
                handler.onToken("a", null);
                handler.onComplete();
            }
        };

        port.stream(LlmRequest.systemUser("s", "hi")).handler(new LlmStreamHandler() {
            @Override
            public void onToken(String content, String reasoningContent) {
            }

            @Override
            public void onToken(String content, String reasoningContent, StreamEventContext context) {
                context.streamingHandle().cancel();
            }

            @Override
            public void onComplete() {
                events.add("complete");
            }

            @Override
            public void onError(String message) {
                events.add(message);
            }
        }).start();

        assertTrue(handle.isCancelled());
        assertTrue(events.isEmpty(), "取消后不应再派发回调");
    }

    @Test
    void guardrailRejectsInput() {
        InputGuardrail deny = input -> GuardrailResult.reject("blocked");
        LlmPort port = new GuardedLlmPort(new FixedPort(),
                Collections.singletonList(deny), null, 0);

        assertThrows(GuardrailException.class,
                () -> port.complete(LlmRequest.systemUser("s", "hi")));
    }

    @Test
    void guardrailRewritesOutput() {
        OutputGuardrail rewrite = output -> GuardrailResult.rewrite("rewritten");
        LlmPort port = new GuardedLlmPort(new FixedPort(), null,
                Collections.singletonList(rewrite), 0);

        assertEquals("rewritten", port.complete(LlmRequest.systemUser("s", "hi")).getContent());
    }
}
