package com.xiongx9527.fw.plus.ai.base.store.vector;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 向量库的元数据过滤能力声明：对齐 LangChain4j 1.x 各 store 对 metadata filter 的能力协商。
 *
 * <p>{@link VectorStorePort} 的实现方通过 {@link #supportedOps()} 声明哪些
 * {@link Filter.Op} 可以原生下推；下推计划由 {@link FilterPushdown} 统一计算。
 * 各后端翻译器见 {@link FilterExpressions}。</p>
 */
public interface FilterCapability {

    /** 不支持任何原生下推，一律客户端后过滤。 */
    FilterCapability NONE = new FilterCapability() {
        @Override
        public Set<Filter.Op> supportedOps() {
            return Collections.emptySet();
        }
    };

    /** 支持全部操作符（后端原生过滤能力完整时可直接用）。 */
    static FilterCapability all() {
        return new FilterCapability() {
            @Override
            public Set<Filter.Op> supportedOps() {
                return EnumSet.allOf(Filter.Op.class);
            }
        };
    }

    /** 本后端可原生下推的操作符集合；空集表示全部客户端后过滤。 */
    Set<Filter.Op> supportedOps();

    /** 是否可原生下推该操作符。 */
    default boolean supports(Filter.Op op) {
        return op != null && supportedOps().contains(op);
    }
}
