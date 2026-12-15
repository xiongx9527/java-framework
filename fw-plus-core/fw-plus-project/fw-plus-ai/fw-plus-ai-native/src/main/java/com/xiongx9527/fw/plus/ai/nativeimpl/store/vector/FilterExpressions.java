package com.xiongx9527.fw.plus.ai.nativeimpl.store.vector;

import com.xiongx9527.fw.plus.ai.base.store.vector.Filter;
import java.util.Map;

/**
 * 过滤表达式翻译器的兼容门面。
 *
 * <p>实现已下沉到中立层 {@link com.xiongx9527.fw.plus.ai.base.store.vector.FilterExpressions}；
 * 本类保留仅为不破坏既有 import，委托调用同一个纯函数实现，行为完全一致。</p>
 *
 * @deprecated 请直接使用 {@link com.xiongx9527.fw.plus.ai.base.store.vector.FilterExpressions}
 */
@Deprecated
public final class FilterExpressions {

    private FilterExpressions() {
    }

    public static String toMilvus(Filter filter) {
        return com.xiongx9527.fw.plus.ai.base.store.vector.FilterExpressions.toMilvus(filter);
    }

    public static Map<String, Object> toElasticsearch(Filter filter) {
        return com.xiongx9527.fw.plus.ai.base.store.vector.FilterExpressions.toElasticsearch(filter);
    }

    public static Map<String, Object> toQdrant(Filter filter) {
        return com.xiongx9527.fw.plus.ai.base.store.vector.FilterExpressions.toQdrant(filter);
    }

    public static String toPgVector(Filter filter) {
        return com.xiongx9527.fw.plus.ai.base.store.vector.FilterExpressions.toPgVector(filter);
    }

    public static Map<String, Object> toWeaviate(Filter filter) {
        return com.xiongx9527.fw.plus.ai.base.store.vector.FilterExpressions.toWeaviate(filter);
    }

    public static String toRedis(Filter filter) {
        return com.xiongx9527.fw.plus.ai.base.store.vector.FilterExpressions.toRedis(filter);
    }
}
