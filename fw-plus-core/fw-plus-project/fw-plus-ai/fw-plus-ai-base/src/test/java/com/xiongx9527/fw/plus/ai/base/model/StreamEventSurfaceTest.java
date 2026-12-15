package com.xiongx9527.fw.plus.ai.base.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * 验证严格对齐 1.x 的流事件面：取消句柄经 {@link LlmStreamHandler#onStreamingHandle} 注入，
 * 在带 {@link StreamEventContext} 的增量回调里通过 {@code context.streamingHandle()} 取得；
 * 取消后不再派发任何回调（含 onComplete / onError）。
 */
public class StreamEventSurfaceTest {

    private static final class FakeHandle implements StreamingHandle {
        private final AtomicBoolean cancelled = new AtomicBoolean();

        @Override
        public void cancel() {
            cancelled.set(true);
        }

        @Override
        public boolean isCancelled() {
            return cancelled.get();
        }
    }

    private static final class UnsupportedHandle implements StreamingHandle {
        @Override
        public void cancel() {
            throw new UnsupportedFeatureException("streaming.cancel");
        }

        @Override
        public boolean isCancelled() {
            return false;
        }
    }

    private static final class ScriptedPort extends AbstractLlmPort {
        private final StreamingHandle handle;

        ScriptedPort(StreamingHandle handle) {
            this.handle = handle;
        }

        @Override
        protected void doStream(LlmRequest request, LlmStreamHandler handler) {
            handler.onStreamingHandle(handle);
            handler.onToken("hello", null);
            handler.onPartialToolCall("t1", "calc", "{\"a\":1}");
            handler.onUnmappedRawEvent("RAW-FRAME");
            handler.onComplete();
        }
    }

    private static final class CapturingHandler implements LlmStreamHandler {
        final List<String> tokens = new ArrayList<String>();
        final List<String> partials = new ArrayList<String>();
        final List<Object> raws = new ArrayList<Object>();
        final List<String> completions = new ArrayList<String>();
        StreamEventContext lastCtx;

        @Override
        public void onToken(String content, String reasoningContent) {
            onToken(content, reasoningContent, null);
        }

        @Override
        public void onToken(String content, String reasoningContent, StreamEventContext context) {
            tokens.add(content);
            lastCtx = context;
        }

        @Override
        public void onComplete() {
            completions.add("done");
        }

        @Override
        public void onPartialToolCall(String id, String name, String argumentsDelta, StreamEventContext context) {
            partials.add(id);
            lastCtx = context;
        }

        @Override
        public void onUnmappedRawEvent(Object rawEvent) {
            raws.add(rawEvent);
        }

        @Override
        public void onError(String message) {
            completions.add("error:" + message);
        }
    }

    @Test
    public void contextExposesInjectedStreamingHandle() {
        FakeHandle handle = new FakeHandle();
        LlmTokenStream stream = new ScriptedPort(handle).stream(
                LlmRequest.builder().model("m").addMessage(ChatMessage.user("x")).build());
        CapturingHandler handler = new CapturingHandler();
        stream.handler(handler).start();

        assertEquals(1, handler.tokens.size());
        assertEquals("hello", handler.tokens.get(0));
        assertEquals(1, handler.partials.size());
        assertEquals("t1", handler.partials.get(0));
        assertEquals(1, handler.raws.size());
        assertNotNull(handler.lastCtx);
        assertSame(handle, handler.lastCtx.streamingHandle());
        assertNotNull(handler.lastCtx.request());
    }

    @Test
    public void cancelFromContextStopsFurtherEvents() {
        final FakeHandle handle = new FakeHandle();
        AbstractLlmPort port = new AbstractLlmPort() {
            @Override
            protected void doStream(LlmRequest request, LlmStreamHandler handler) {
                handler.onStreamingHandle(handle);
                handler.onToken("before", null);
                handler.onUnmappedRawEvent("should-be-dropped");
                handler.onComplete();
            }
        };
        LlmTokenStream stream = port.stream(LlmRequest.builder()
                .model("m").addMessage(ChatMessage.user("x")).build());

        final List<Object> afterCancel = new ArrayList<Object>();
        LlmStreamHandler handler = new LlmStreamHandler() {
            @Override
            public void onToken(String content, String reasoningContent) {
            }

            @Override
            public void onToken(String content, String reasoningContent, StreamEventContext context) {
                context.streamingHandle().cancel();
            }

            @Override
            public void onComplete() {
                afterCancel.add("complete");
            }

            @Override
            public void onUnmappedRawEvent(Object rawEvent) {
                afterCancel.add(rawEvent);
            }

            @Override
            public void onError(String message) {
                afterCancel.add(message);
            }
        };
        stream.handler(handler).start();

        assertTrue(afterCancel.isEmpty(), "cancel 之后不应再派发任何回调");
        assertTrue(handle.isCancelled());
    }

    @Test
    public void unsupportedCancelThrows() {
        StreamingHandle handle = new UnsupportedHandle();
        try {
            handle.cancel();
            fail("不支持取消的实现应抛 UnsupportedFeatureException");
        } catch (UnsupportedFeatureException expected) {
            assertEquals("streaming.cancel", expected.getFeature());
        }
        assertFalse(handle.isCancelled());
    }

    @Test
    public void defaultContextOverloadDelegatesToPlain() {
        final List<String> seen = new ArrayList<String>();
        LlmStreamHandler only = new LlmStreamHandler() {
            @Override
            public void onToken(String content, String reasoningContent) {
                seen.add(content);
            }

            @Override
            public void onComplete() {
            }

            @Override
            public void onError(String message) {
            }
        };
        only.onToken("a", null, new StreamEventContext(null, null));
        assertEquals(1, seen.size());
        assertFalse(seen.isEmpty());
    }
}
