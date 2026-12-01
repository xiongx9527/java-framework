package com.xiongx9527.fw.plus.common.ratelimit;

import com.xiongx9527.fw.plus.common.enums.ErrorCategory;
import com.xiongx9527.fw.plus.common.enums.ErrorSource;
import com.xiongx9527.fw.plus.common.exception.BizException;

/**
 * 限流拦截异常：窗口内请求超限时由限流切面抛出，
 * 由业务侧全局异常处理器统一转为 HTTP 429（统一结果信封 + Retry-After）。
 *
 * <p>继承 {@link BizException}，携带统一状态码 {@link #CODE}
 * （CLIENT + RATE_LIMIT + 001 = 40006001），复用框架统一错误码 / i18n 体系。
 * 保留自定义提示（来自 {@link RateLimit#message()}）与本次生效窗口
 * （来自 {@link RateLimit#windowSec()}）。</p>
 */
public class RateLimitBlockedException extends BizException {

    private static final long serialVersionUID = 1L;

    /** 状态码 40006001（CLIENT/RATE_LIMIT/001 限流）。 */
    public static final int CODE = ErrorSource.CLIENT.getCode() * 1_000_000
            + ErrorCategory.RATE_LIMIT.getCode() * 1_000 + 1;

    private final String detailOverride;
    private final long windowSec;

    public RateLimitBlockedException() {
        this(null, -1L);
    }

    public RateLimitBlockedException(String detailOverride) {
        this(detailOverride, -1L);
    }

    /**
     * @param detailOverride 自定义拦截提示（可为空，由处理器回退 i18n 默认文案）
     * @param windowSec      本次生效窗口（秒，&lt;=0 表示由处理器回退全局窗口）
     */
    public RateLimitBlockedException(String detailOverride, long windowSec) {
        super(CODE, (String) null);
        this.detailOverride = detailOverride;
        this.windowSec = windowSec;
    }

    /** 自定义拦截提示；为空表示使用默认文案。 */
    public String getDetailOverride() {
        return detailOverride;
    }

    /** 本次生效窗口（秒）；&lt;=0 表示未携带。 */
    public long getWindowSec() {
        return windowSec;
    }
}
