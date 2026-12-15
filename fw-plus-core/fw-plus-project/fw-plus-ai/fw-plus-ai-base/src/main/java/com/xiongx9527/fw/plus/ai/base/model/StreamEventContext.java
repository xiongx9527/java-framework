package com.xiongx9527.fw.plus.ai.base.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 流式事件附带的上下文，严格对齐 LangChain4j 1.x 各 {@code *Context} 重载。
 *
 * <p>1.x 的带 Context 增量回调（如 {@code onPartialResponse(resp, ctx)}）只携带一个
 * {@link StreamingHandle}（{@code ctx.streamingHandle()}），供调用方在回调内取消流；
 * 句柄在第一个增量事件到来时才可用，此前为 {@code null}。本类保持一致，通过
 * {@link #streamingHandle()} 暴露句柄，另附原始 {@link #request()} 与跨事件可写的
 * {@link #attributes()}。</p>
 *
 * <p>句柄由 adapter 在流启动后经 {@link LlmStreamHandler#onStreamingHandle(StreamingHandle)} 注入，
 * 晚于本上下文的创建，因此内部持有可更新引用；回调发生时读取到的即为已注入的句柄。</p>
 *
 * <p>非流式调用（{@code complete}）路径下 {@link #streamingHandle()} 为 {@code null}；
 * {@link #attributes()} 在整次调用内为同一个 {@link Map} 实例，可安全用于跨事件累积。</p>
 */
public final class StreamEventContext {

    private final AtomicReference<StreamingHandle> handleRef;

    private final LlmRequest request;

    private final Map<String, Object> attributes = new LinkedHashMap<String, Object>();

    StreamEventContext(AtomicReference<StreamingHandle> handleRef, LlmRequest request) {
        this.handleRef = handleRef;
        this.request = request;
    }

    /**
     * 本次流的取消句柄；首个增量事件前为 {@code null}。
     *
     * <p>对齐 1.x {@code PartialResponseContext.streamingHandle()}；调用 {@link StreamingHandle#cancel()}
     * 后不再有回调。非流式路径为 {@code null}。</p>
     */
    public StreamingHandle streamingHandle() {
        return handleRef == null ? null : handleRef.get();
    }

    /** 触发本次调用的原始请求。 */
    public LlmRequest request() {
        return request;
    }

    /** 跨事件可写属性；同一调用内所有事件共享同一 {@link Map} 实例。 */
    public Map<String, Object> attributes() {
        return attributes;
    }
}
