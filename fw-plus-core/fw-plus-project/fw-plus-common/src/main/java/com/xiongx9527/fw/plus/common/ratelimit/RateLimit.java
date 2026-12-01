package com.xiongx9527.fw.plus.common.ratelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流注解（基于 Sentinel 流控，通用能力，不限于认证端点）。
 *
 * <p>标注在控制器方法上，窗口内对同一维度只放行 {@link #count()} 次，超限返回 429。
 * 与 {@code @Debounce}（窗口内只放行一次）不同：本注解是计数限流，适合正常会多次调用、
 * 但需限制频率的接口（如 OAuth token 端点按 client_id + IP 防爆破 client_secret、登录防爆破等）。</p>
 *
 * <p>限流维度由「接口 + 可选参数」组成：</p>
 * <ul>
 *   <li>{@link #args()}：纳入键的方法参数（参数名或索引 0/#0/p0，'*' 表示全部）；
 *       作为 Sentinel 热点参数（{@code ParamFlowRule#setParamIdx}）按值分别计数；</li>
 *   <li>未指定参数时退化为接口级 QPS 流控（{@code FlowRule}）。</li>
 * </ul>
 *
 * <p>注解仅定义元数据，无 Sentinel 依赖；切面在 fw-plus-boot-autoconfigure 装配。
 * 全局开关 {@code fw.plus.ratelimit.enabled} 缺省 true，未引入 Sentinel 时切面不生效。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /** 窗口内允许的最大请求数（QPS 或热点参数每窗口次数）。 */
    double count();

    /** 统计窗口（秒）；仅热点参数模式有效，QPS 模式忽略。 */
    int windowSec() default 1;

    /**
     * 纳入限流维度的参数选择（参数名或索引 0/#0/p0；'*' 表示全部）。
     * 单个参数时按该参数值做热点限流；多个参数时拼接为单一热点键。
     */
    String[] args() default {};

    /** 自定义拦截提示；为空时用 i18n 默认文案（fw.boot.ratelimit.too_frequent）。 */
    String message() default "";
}
