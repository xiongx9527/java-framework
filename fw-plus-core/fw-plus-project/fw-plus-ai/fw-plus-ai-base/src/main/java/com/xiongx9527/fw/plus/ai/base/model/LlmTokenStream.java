package com.xiongx9527.fw.plus.ai.base.model;

import com.xiongx9527.fw.plus.ai.base.intent.IntentEvent;
import com.xiongx9527.fw.plus.ai.base.retrieval.RetrievalEvent;
import com.xiongx9527.fw.plus.ai.base.tool.PartialToolCallAccumulator;
import com.xiongx9527.fw.plus.ai.base.tool.ToolExecutionRequest;
import com.xiongx9527.fw.plus.ai.base.tool.ToolExecutionResult;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** 可配置回调并显式启动的一次 LLM 流式调用。 */
public final class LlmTokenStream {

    /** 启动实际调用，并将流事件交给提供的处理器。 */
    public interface Starter {
        void start(LlmStreamHandler handler);
    }

    private final Starter starter;
    private final List<LlmStreamHandler> handlers = new ArrayList<LlmStreamHandler>();
    private final List<Consumer<LlmResponse>> completeResponseHandlers = new ArrayList<Consumer<LlmResponse>>();
    private final AtomicBoolean started = new AtomicBoolean();

    private LlmTokenStream(Starter starter) {
        if (starter == null) {
            throw new IllegalArgumentException("stream starter is required");
        }
        this.starter = starter;
    }

    public static LlmTokenStream create(Starter starter) {
        return new LlmTokenStream(starter);
    }

    /** 注册正文和思考过程增量回调。 */
    public synchronized LlmTokenStream onToken(BiConsumer<String, String> callback) {
        ensureNotStarted();
        if (callback != null) {
            handlers.add(new HandlerAdapter() {
                @Override
                public void onToken(String content, String reasoningContent) {
                    callback.accept(content, reasoningContent);
                }
            });
        }
        return this;
    }

    /** 注册正文增量回调。 */
    public synchronized LlmTokenStream onPartialResponse(Consumer<String> callback) {
        ensureNotStarted();
        if (callback == null) {
            return this;
        }
        return onToken((content, reasoning) -> callback.accept(content));
    }

    /** 注册思考过程增量回调。 */
    public synchronized LlmTokenStream onPartialThinking(Consumer<String> callback) {
        ensureNotStarted();
        if (callback == null) {
            return this;
        }
        return onToken((content, reasoning) -> callback.accept(reasoning));
    }

    public synchronized LlmTokenStream onComplete(Runnable callback) {
        ensureNotStarted();
        if (callback != null) {
            handlers.add(new HandlerAdapter() {
                @Override
                public void onComplete() {
                    callback.run();
                }
            });
        }
        return this;
    }

    public synchronized LlmTokenStream onError(Consumer<Throwable> callback) {
        ensureNotStarted();
        if (callback != null) {
            handlers.add(new HandlerAdapter() {
                @Override
                public void onError(String message) {
                    callback.accept(new LlmException(message));
                }
            });
        }
        return this;
    }

    /** 注册最终聚合响应回调，包含正文、思考过程、用量和工具调用。 */
    public synchronized LlmTokenStream onCompleteResponse(Consumer<LlmResponse> callback) {
        ensureNotStarted();
        if (callback != null) {
            completeResponseHandlers.add(callback);
        }
        return this;
    }

    /** 注册检索完成事件。 */
    public synchronized LlmTokenStream onRetrieved(Consumer<RetrievalEvent> callback) {
        ensureNotStarted();
        if (callback != null) {
            handlers.add(new HandlerAdapter() {
                @Override
                public void onRetrieval(RetrievalEvent event) {
                    callback.accept(event);
                }
            });
        }
        return this;
    }

    /** 注册工具执行完成事件。 */
    public synchronized LlmTokenStream onToolExecuted(Consumer<ToolExecutionResult> callback) {
        ensureNotStarted();
        if (callback != null) {
            handlers.add(new HandlerAdapter() {
                @Override
                public void onToolResponse(ToolExecutionResult result) {
                    callback.accept(result);
                }
            });
        }
        return this;
    }

    /** 注册完整事件处理器，适用于工具、检索、意图、上下文和用量等事件。 */
    public synchronized LlmTokenStream handler(LlmStreamHandler handler) {
        ensureNotStarted();
        if (handler != null) {
            handlers.add(handler);
        }
        return this;
    }

    /** 启动流。每个流对象只能启动一次。 */
    public void start() {
        if (!started.compareAndSet(false, true)) {
            throw new IllegalStateException("token stream has already been started");
        }
        final List<LlmStreamHandler> registered;
        final List<Consumer<LlmResponse>> responseHandlers;
        synchronized (this) {
            registered = new ArrayList<LlmStreamHandler>(handlers);
            responseHandlers = new ArrayList<Consumer<LlmResponse>>(completeResponseHandlers);
        }
        CompositeHandler composite = new CompositeHandler(registered, responseHandlers);
        try {
            starter.start(composite);
        } catch (RuntimeException e) {
            composite.onError(errorMessage(e));
        }
    }

    private synchronized void ensureNotStarted() {
        if (started.get()) {
            throw new IllegalStateException("callbacks cannot be registered after token stream start");
        }
    }

    private static String errorMessage(Throwable error) {
        return error.getMessage() == null || error.getMessage().isEmpty()
                ? error.getClass().getSimpleName() : error.getMessage();
    }

    private abstract static class HandlerAdapter implements LlmStreamHandler {
        @Override public void onToken(String content, String reasoningContent) { }
        @Override public void onComplete() { }
        @Override public void onError(String message) { }
    }

    private static final class CompositeHandler implements LlmStreamHandler {
        private final List<LlmStreamHandler> delegates;
        private final List<Consumer<LlmResponse>> responseHandlers;
        private final StringBuilder content = new StringBuilder();
        private final StringBuilder reasoning = new StringBuilder();
        private final List<ToolExecutionRequest> toolCalls = new ArrayList<ToolExecutionRequest>();

        private final PartialToolCallAccumulator toolAccumulator = new PartialToolCallAccumulator();

        private LlmUsage usage = LlmUsage.ZERO;
        private String finishReason;

        private CompositeHandler(List<LlmStreamHandler> delegates,
                                 List<Consumer<LlmResponse>> responseHandlers) {
            this.delegates = delegates;
            this.responseHandlers = responseHandlers;
        }

        @Override public void onToken(String content, String reasoningContent) {
            synchronized (this) {
                if (content != null) this.content.append(content);
                if (reasoningContent != null) this.reasoning.append(reasoningContent);
            }
            for (LlmStreamHandler delegate : delegates) delegate.onToken(content, reasoningContent);
        }
        @Override public void onComplete() {
            LlmResponse response;
            synchronized (this) {
                List<ToolExecutionRequest> accumulated = toolAccumulator.drainComplete();
                if (!accumulated.isEmpty()) {
                    toolCalls.addAll(accumulated);
                }
                response = LlmResponse.builder()
                        .content(content.length() == 0 ? null : content.toString())
                        .reasoningContent(reasoning.length() == 0 ? null : reasoning.toString())
                        .usage(usage)
                        .toolCalls(toolCalls)
                        .finishReason(finishReason)
                        .build();
            }
            for (Consumer<LlmResponse> callback : responseHandlers) callback.accept(response);
            for (LlmStreamHandler delegate : delegates) delegate.onComplete();
        }
        @Override public void onError(String message) {
            for (LlmStreamHandler delegate : delegates) delegate.onError(message);
        }
        @Override public void onToolCall(ToolExecutionRequest call) {
            if (call != null) {
                synchronized (this) {
                    toolCalls.add(call);
                }
                toolAccumulator.onComplete(call);
            }
            for (LlmStreamHandler delegate : delegates) delegate.onToolCall(call);
        }
        @Override public void onPartialToolCall(String id, String name, String argumentsDelta) {
            toolAccumulator.onPartial(id, name, argumentsDelta);
            for (LlmStreamHandler delegate : delegates) {
                delegate.onPartialToolCall(id, name, argumentsDelta);
            }
        }
        @Override public void onCompleteToolCall(ToolExecutionRequest call) {
            if (call != null) {
                toolAccumulator.onComplete(call);
            }
            for (LlmStreamHandler delegate : delegates) delegate.onCompleteToolCall(call);
        }
        @Override public void onToolResponse(ToolExecutionResult result) {
            for (LlmStreamHandler delegate : delegates) delegate.onToolResponse(result);
        }
        @Override public void onIntent(IntentEvent event) {
            for (LlmStreamHandler delegate : delegates) delegate.onIntent(event);
        }
        @Override public void onRetrieval(RetrievalEvent event) {
            for (LlmStreamHandler delegate : delegates) delegate.onRetrieval(event);
        }
        @Override public void onContextInject(ContextInjectEvent event) {
            for (LlmStreamHandler delegate : delegates) delegate.onContextInject(event);
        }
        @Override public void onUsage(long totalTokens) {
            synchronized (this) {
                usage = new LlmUsage(0L, 0L, totalTokens);
            }
            for (LlmStreamHandler delegate : delegates) delegate.onUsage(totalTokens);
        }
        @Override public void onUsageDetail(long inputTokens, long outputTokens, long totalTokens) {
            synchronized (this) {
                usage = new LlmUsage(inputTokens, outputTokens, totalTokens);
            }
            for (LlmStreamHandler delegate : delegates) {
                delegate.onUsageDetail(inputTokens, outputTokens, totalTokens);
            }
        }
        @Override public void onFinish(String reason) {
            synchronized (this) {
                finishReason = reason;
            }
            for (LlmStreamHandler delegate : delegates) delegate.onFinish(reason);
        }
        @Override public void onUnmappedRawEvent(Object rawEvent) {
            for (LlmStreamHandler delegate : delegates) delegate.onUnmappedRawEvent(rawEvent);
        }
        @Override public void onToken(String content, String reasoningContent, StreamEventContext context) {
            for (LlmStreamHandler delegate : delegates) delegate.onToken(content, reasoningContent, context);
        }
        @Override public void onPartialToolCall(String id, String name, String argumentsDelta, StreamEventContext context) {
            toolAccumulator.onPartial(id, name, argumentsDelta);
            for (LlmStreamHandler delegate : delegates) delegate.onPartialToolCall(id, name, argumentsDelta, context);
        }
        @Override public void onCompleteToolCall(ToolExecutionRequest call, StreamEventContext context) {
            if (call != null) {
                toolAccumulator.onComplete(call);
            }
            for (LlmStreamHandler delegate : delegates) delegate.onCompleteToolCall(call, context);
        }
        @Override public void onToolCall(ToolExecutionRequest call, StreamEventContext context) {
            if (call != null) {
                synchronized (this) {
                    toolCalls.add(call);
                }
                toolAccumulator.onComplete(call);
            }
            for (LlmStreamHandler delegate : delegates) delegate.onToolCall(call, context);
        }
        @Override public void onToolResponse(ToolExecutionResult result, StreamEventContext context) {
            for (LlmStreamHandler delegate : delegates) delegate.onToolResponse(result, context);
        }
    }
}
