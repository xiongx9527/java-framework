package com.xiongx9527.fw.plus.ai.base.model;

import com.xiongx9527.fw.plus.ai.base.intent.IntentEvent;
import com.xiongx9527.fw.plus.ai.base.retrieval.RetrievalEvent;
import com.xiongx9527.fw.plus.ai.base.tool.ToolExecutionRequest;
import com.xiongx9527.fw.plus.ai.base.tool.ToolExecutionResult;

/**
 * 转发型流式处理器：实现 {@link LlmStreamHandler} 的全部事件方法并原样转发给下游。
 *
 * <p>供装饰器基类使用——装饰器只需覆写关心的事件，其余事件无需再写一遍 20+ 个转发方法。
 * 带 {@link StreamEventContext} 的重载忠实转发到下游同签名方法，因此子类可覆写任意基础或带上下文重载
 * 来改变行为；{@link #onStreamingHandle(StreamingHandle)} 同样透传，使底层取消句柄沿装饰器链抵达调用方。</p>
 */
public class DelegatingLlmStreamHandler implements LlmStreamHandler {

    private final LlmStreamHandler delegate;

    protected DelegatingLlmStreamHandler(LlmStreamHandler delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("delegate handler is required");
        }
        this.delegate = delegate;
    }

    protected final LlmStreamHandler delegate() {
        return delegate;
    }

    @Override
    public void onToken(String content, String reasoningContent) {
        delegate.onToken(content, reasoningContent);
    }

    @Override
    public void onComplete() {
        delegate.onComplete();
    }

    @Override
    public void onError(String message) {
        delegate.onError(message);
    }

    @Override
    public void onToolCall(ToolExecutionRequest call) {
        delegate.onToolCall(call);
    }

    @Override
    public void onPartialToolCall(String id, String name, String argumentsDelta) {
        delegate.onPartialToolCall(id, name, argumentsDelta);
    }

    @Override
    public void onCompleteToolCall(ToolExecutionRequest call) {
        delegate.onCompleteToolCall(call);
    }

    @Override
    public void onToolResponse(ToolExecutionResult result) {
        delegate.onToolResponse(result);
    }

    @Override
    public void onIntent(IntentEvent event) {
        delegate.onIntent(event);
    }

    @Override
    public void onRetrieval(RetrievalEvent event) {
        delegate.onRetrieval(event);
    }

    @Override
    public void onContextInject(ContextInjectEvent event) {
        delegate.onContextInject(event);
    }

    @Override
    public void onUsage(long totalTokens) {
        delegate.onUsage(totalTokens);
    }

    @Override
    public void onUsageDetail(long inputTokens, long outputTokens, long totalTokens) {
        delegate.onUsageDetail(inputTokens, outputTokens, totalTokens);
    }

    @Override
    public void onFinish(String finishReason) {
        delegate.onFinish(finishReason);
    }

    @Override
    public void onUnmappedRawEvent(Object rawEvent) {
        delegate.onUnmappedRawEvent(rawEvent);
    }

    @Override
    public void onToken(String content, String reasoningContent, StreamEventContext context) {
        delegate.onToken(content, reasoningContent, context);
    }

    @Override
    public void onPartialToolCall(String id, String name, String argumentsDelta, StreamEventContext context) {
        delegate.onPartialToolCall(id, name, argumentsDelta, context);
    }

    @Override
    public void onCompleteToolCall(ToolExecutionRequest call, StreamEventContext context) {
        delegate.onCompleteToolCall(call, context);
    }

    @Override
    public void onToolCall(ToolExecutionRequest call, StreamEventContext context) {
        delegate.onToolCall(call, context);
    }

    @Override
    public void onToolResponse(ToolExecutionResult result, StreamEventContext context) {
        delegate.onToolResponse(result, context);
    }

    @Override
    public void onStreamingHandle(StreamingHandle handle) {
        delegate.onStreamingHandle(handle);
    }
}
