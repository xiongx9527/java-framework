package com.xiongx9527.fw.plus.ai.base.store.vector;

import java.util.Set;

/**
 * 过滤下推计划与回退协议：把 native 六后端一致的"翻译失败 → 客户端后过滤"做法抽象为统一契约。
 *
 * <p>翻译器（{@link FilterExpressions}）返回 {@code null} 表示该条件无法完整下推；
 * 此时调用方必须用原 {@link Filter} 对召回结果执行 {@link Filter#matches(java.util.Map)}，
 * 绝不静默放宽条件。为避免后过滤后不足 topK，召回量按 {@link #candidateLimit(int, boolean)} 放大。</p>
 */
public final class FilterPushdown {

    private FilterPushdown() {
    }

    /** 过滤条件是否可完整下推；组合节点要求所有子节点都可下推。 */
    public static boolean fullySupported(Filter filter, Set<Filter.Op> supported) {
        if (filter == null || filter.isNoOp()) {
            return true;
        }
        if (supported == null || !supported.contains(filter.op())) {
            return false;
        }
        for (Filter child : filter.children()) {
            if (!fullySupported(child, supported)) {
                return false;
            }
        }
        return true;
    }

    /** 客户端后过滤使用的条件：原样返回，由调用方逐条执行 {@link Filter#matches(java.util.Map)}。 */
    public static Filter clientSideFallback(Filter filter) {
        return filter;
    }

    /**
     * 召回候选数：可完整下推时等于 topK，否则放大到 {@code max(topK * 10, 200)}，
     * 避免后过滤后不足 topK（沿用 native 各后端既有策略）。
     */
    public static int candidateLimit(int topK, boolean fullySupported) {
        if (fullySupported) {
            return Math.max(topK, 1);
        }
        return Math.max(topK * 10, 200);
    }
}
