package com.xiongx9527.fw.plus.ai.base.model;

/**
 * 流取消句柄，严格对齐 LangChain4j 1.x 的 {@code dev.langchain4j.model.chat.response.StreamingHandle}。
 *
 * <p><b>实验性契约</b>（1.x 标注 {@code @Experimental}，Since 1.8.0），后续版本可能调整。</p>
 *
 * <p>句柄由 adapter 创建，通过 {@link LlmStreamHandler#onStreamingHandle(StreamingHandle)}
 * 注入到事件上下文，调用方在带 Context 的增量回调里通过 {@link StreamEventContext#streamingHandle()} 取得；
 * 与 1.x 一致，句柄在第一个增量事件到来时才可用，此前为 {@code null}。</p>
 *
 * <p><b>取消语义（严格对齐）</b>：调用 {@link #cancel()} 之后不再派发任何回调，包括
 * {@code onComplete} 与 {@code onError}；adapter 必须保证这一点。实现不支持取消时，
 * {@code cancel()} 应抛 {@link UnsupportedFeatureException}，不做"只置位不中断"的静默降级。</p>
 *
 * <p>同步 {@code complete()} 路径没有取消能力——1.x 的同步 {@code chat()} 同样没有；
 * 需要取消请走 {@link LlmPort#stream(LlmRequest)} 并从上下文取本句柄。</p>
 */
public interface StreamingHandle {

    /** 取消本次流。取消后不得再有任何回调；不支持取消的实现抛 {@link UnsupportedFeatureException}。 */
    void cancel();

    /** 是否已通过 {@link #cancel()} 取消。 */
    boolean isCancelled();
}
