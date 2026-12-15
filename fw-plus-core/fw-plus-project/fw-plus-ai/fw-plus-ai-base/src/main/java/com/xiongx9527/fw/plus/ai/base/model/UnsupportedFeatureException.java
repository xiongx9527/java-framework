package com.xiongx9527.fw.plus.ai.base.model;

/**
 * 能力不支持异常，对齐 LangChain4j 1.x 的 {@code dev.langchain4j.exception.UnsupportedFeatureException}。
 *
 * <p>典型场景：adapter 的流不能取消时，{@link StreamingHandle#cancel()} 抛本异常，
 * 而不是静默忽略取消请求。</p>
 */
public class UnsupportedFeatureException extends LlmException {

    private final String feature;

    public UnsupportedFeatureException(String feature) {
        super("feature not supported: " + feature);
        this.feature = feature;
    }

    public UnsupportedFeatureException(String feature, Throwable cause) {
        super("feature not supported: " + feature, cause);
        this.feature = feature;
    }

    /** 不受支持的能力标识（如 {@code streaming.cancel}）。 */
    public String getFeature() {
        return feature;
    }
}
