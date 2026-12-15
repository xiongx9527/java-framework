package com.xiongx9527.fw.plus.ai.support.retrieval;

import com.xiongx9527.fw.plus.ai.base.retrieval.Retriever;
import com.xiongx9527.fw.plus.ai.base.retrieval.Retrieved;
import com.xiongx9527.fw.plus.ai.base.retrieval.RetrievalQuery;
import com.xiongx9527.fw.plus.ai.base.retrieval.DocumentRetriever;
import com.xiongx9527.fw.plus.ai.base.store.vector.Document;
import java.io.Closeable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 混合检索：多路并行（每路按 topK 截断）+ 融合。
 *
 * <p>所有子任务并行扇出，总耗时约等于最慢一路；结果按<b>声明顺序</b>收集后交给
 * {@link Fusion#fuse}，因此权重映射稳定、不受完成先后影响。单路异常只记日志跳过并留空位，
 * 不让整体失败。</p>
 */
public class HybridRetriever implements DocumentRetriever, Closeable {

    private static final Logger log = LoggerFactory.getLogger(HybridRetriever.class);

    private final List<Retriever<Document>> retrievers;

    private final List<Double> weights;

    private final FusionMode mode;

    private final ExecutorService executor;

    public HybridRetriever(List<Retriever<Document>> retrievers, List<Double> weights, FusionMode mode) {
        if (retrievers == null || retrievers.isEmpty()) {
            throw new IllegalArgumentException("at least one retriever is required");
        }
        this.retrievers = retrievers;
        this.weights = weights;
        this.mode = mode == null ? FusionMode.WEIGHTED : mode;
        final AtomicInteger sequence = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(retrievers.size(), new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread thread = new Thread(r, "hybrid-retriever-" + sequence.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            }
        });
    }

    @Override
    public List<Retrieved<Document>> retrieve(RetrievalQuery query) {
        List<Future<List<Retrieved<Document>>>> futures =
                new ArrayList<Future<List<Retrieved<Document>>>>(retrievers.size());
        for (Retriever<Document> retriever : retrievers) {
            final Retriever<Document> current = retriever;
            futures.add(executor.submit(() -> current.retrieve(query)));
        }

        // 按声明顺序取结果，保证 weights 与结果位置一致
        List<List<Retrieved<Document>>> lists =
                new ArrayList<List<Retrieved<Document>>>(futures.size());
        boolean interrupted = false;
        for (int i = 0; i < futures.size(); i++) {
            Future<List<Retrieved<Document>>> future = futures.get(i);
            if (interrupted) {
                future.cancel(true);
                lists.add(Collections.<Retrieved<Document>>emptyList());
                continue;
            }
            try {
                List<Retrieved<Document>> list = future.get();
                lists.add(list == null ? Collections.<Retrieved<Document>>emptyList() : list);
            } catch (InterruptedException e) {
                interrupted = true;
                Thread.currentThread().interrupt();
                future.cancel(true);
                lists.add(Collections.<Retrieved<Document>>emptyList());
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                log.warn("hybrid retriever branch failed: {}",
                        cause == null ? e.getMessage() : cause.getMessage());
                lists.add(Collections.<Retrieved<Document>>emptyList());
            }
        }
        return Fusion.fuse(lists, weights, mode, query.getTopK(), Document::getId);
    }

    /** 释放本实例持有的检索线程池。 */
    @Override
    public void close() {
        executor.shutdownNow();
    }
}
