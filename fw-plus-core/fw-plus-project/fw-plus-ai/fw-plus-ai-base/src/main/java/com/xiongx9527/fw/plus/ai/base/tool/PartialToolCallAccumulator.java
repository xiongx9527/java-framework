package com.xiongx9527.fw.plus.ai.base.tool;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 增量工具调用聚合器：对齐 LangChain4j 1.x {@code PartialToolCall} 的累加语义。
 *
 * <p>上游分片下发 {@code tool_calls}（id / name / arguments 逐片到达）时，按 id 聚合出
 * 完整的 {@link ToolExecutionRequest}。带 id 的调用以 id 为聚合键；无 id 时退化为按 name
 * 聚合（同轮同名多次调用仍可能冲突，需上游提供 id 才能完全区分）。</p>
 *
 * <p>本类只负责"仅收到 partial 事件、没有显式 complete 事件"的降级场景：
 * 显式回调 {@code onToolCall}/{@code onCompleteToolCall} 时调用 {@link #onComplete(ToolExecutionRequest)}
 * 标记该调用已被完整事件覆盖，避免 {@link #drainComplete()} 重复产出。</p>
 */
public final class PartialToolCallAccumulator {

    private final Map<String, Pending> pending = new LinkedHashMap<String, Pending>();

    /** 收到一段参数增量。 */
    public synchronized void onPartial(String id, String name, String argumentsDelta) {
        String key = key(id, name);
        Pending current = pending.get(key);
        if (current == null) {
            current = new Pending();
            current.id = id;
            pending.put(key, current);
        }
        if (name != null && !name.isEmpty()) {
            current.name = name;
        }
        if (argumentsDelta != null) {
            current.arguments.append(argumentsDelta);
        }
    }

    /** 标记某个调用已由完整事件产出，后续不再由本聚合器重复产出。 */
    public synchronized void onComplete(ToolExecutionRequest call) {
        if (call == null) {
            return;
        }
        pending.remove(key(call.getId(), call.getName()));
    }

    /** 取出所有"只有 partial 事件"的完整调用，并清空聚合状态。 */
    public synchronized List<ToolExecutionRequest> drainComplete() {
        List<ToolExecutionRequest> result = new ArrayList<ToolExecutionRequest>();
        for (Pending current : pending.values()) {
            result.add(new ToolExecutionRequest(current.id, current.name, current.arguments.toString()));
        }
        pending.clear();
        return result;
    }

    /** 是否存在尚未收口的增量调用。 */
    public synchronized boolean hasPending() {
        return !pending.isEmpty();
    }

    private static String key(String id, String name) {
        if (id != null && !id.isEmpty()) {
            return id;
        }
        return name == null ? "" : name;
    }

    private static final class Pending {
        private String id;
        private String name;
        private final StringBuilder arguments = new StringBuilder();
    }
}
