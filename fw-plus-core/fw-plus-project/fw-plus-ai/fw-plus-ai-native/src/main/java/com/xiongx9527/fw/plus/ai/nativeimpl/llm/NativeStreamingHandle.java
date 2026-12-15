package com.xiongx9527.fw.plus.ai.nativeimpl.llm;

import com.xiongx9527.fw.plus.ai.base.model.StreamingHandle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.sse.EventSource;

/**
 * native SSE 后端的流取消句柄。
 *
 * <p>由 adapter 创建并持有真实 IO 资源（{@link EventSource}），经
 * {@code handler.onStreamingHandle(handle)} 注入到事件上下文；调用方在带 Context 的回调里
 * 通过 {@code context.streamingHandle()} 取得后调用 {@link #cancel()}，会关闭 SSE 连接并
 * 唤醒 await 线程。取消后本后端不再派发任何回调。</p>
 */
final class NativeStreamingHandle implements StreamingHandle {

    private final AtomicBoolean cancelled = new AtomicBoolean();

    private final CountDownLatch done;

    private volatile EventSource eventSource;

    NativeStreamingHandle(CountDownLatch done) {
        this.done = done;
    }

    /** 绑定实际连接；事件回调先于绑定到达时，回调内仍可通过自身 es 参数关闭。 */
    void bind(EventSource eventSource) {
        this.eventSource = eventSource;
    }

    @Override
    public void cancel() {
        cancelled.set(true);
        EventSource es = eventSource;
        if (es != null) {
            es.cancel();
        }
        done.countDown();
    }

    @Override
    public boolean isCancelled() {
        return cancelled.get();
    }
}
