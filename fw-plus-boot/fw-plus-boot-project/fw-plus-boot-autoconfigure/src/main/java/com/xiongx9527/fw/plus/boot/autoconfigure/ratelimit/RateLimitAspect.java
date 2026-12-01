package com.xiongx9527.fw.plus.boot.autoconfigure.ratelimit;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import com.xiongx9527.fw.plus.common.ratelimit.RateLimit;
import com.xiongx9527.fw.plus.common.ratelimit.RateLimitBlockedException;
import com.xiongx9527.fw.plus.common.ratelimit.RateLimitProperties;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 接口限流切面：拦截标注 {@link RateLimit} 的方法，用 Sentinel 流控规则判定，
 * 超限抛 {@link RateLimitBlockedException}（业务侧映射为 429）。
 *
 * <p>规则按资源名懒注册一次（{@link #registered} 去重），避免每次请求重写规则集。
 * 有 {@link RateLimit#args()} 时注册热点参数规则（按参数值分别计数），
 * 否则注册接口级 QPS 规则。Sentinel 异常时放行（限流是保护措施，不应中断业务）。</p>
 */
@Aspect
@Order(49)
public class RateLimitAspect {

    private static final Logger log = LoggerFactory.getLogger(RateLimitAspect.class);

    /** 已注册规则的资源名集合（懒注册去重）。 */
    private final Set<String> registered = ConcurrentHashMap.newKeySet();

    private final RateLimitProperties properties;

    public RateLimitAspect(RateLimitProperties properties) {
        this.properties = properties;
    }

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint pjp, RateLimit rateLimit) throws Throwable {
        if (!properties.isEnabled()) {
            return pjp.proceed();
        }
        MethodSignature ms = (MethodSignature) pjp.getSignature();
        Method method = ms.getMethod();
        String resource = resourceOf(method);
        ensureRule(resource, rateLimit);

        String[] selected = selectArgs(method, pjp.getArgs(), rateLimit.args());
        Entry entry = null;
        try {
            if (selected.length == 0) {
                entry = SphU.entry(resource, EntryType.IN);
            } else {
                // 单参数直接传值；多参数拼成单一热点键
                Object hotKey = selected.length == 1 ? selected[0] : join(selected);
                entry = SphU.entry(resource, EntryType.IN, 1, hotKey);
            }
            return pjp.proceed();
        } catch (BlockException e) {
            String message = rateLimit.message().isEmpty() ? properties.getMessage() : rateLimit.message();
            throw new RateLimitBlockedException(message, rateLimit.windowSec());
        } catch (RateLimitBlockedException e) {
            throw e;
        } catch (RuntimeException e) {
            // Sentinel 内部异常放行，不因限流组件故障中断业务
            log.info("限流判定异常（放行）: {}", e.getMessage());
            return pjp.proceed();
        } finally {
            if (entry != null) {
                entry.exit();
            }
        }
    }

    /** 资源名：类名#方法名（全局唯一，避免不同类同名方法共用规则）。 */
    private static String resourceOf(Method method) {
        return method.getDeclaringClass().getName() + "#" + method.getName();
    }

    /** 懒注册规则：首次使用时注册，后续复用。 */
    private void ensureRule(String resource, RateLimit rateLimit) {
        if (registered.contains(resource)) {
            return;
        }
        synchronized (this) {
            if (!registered.add(resource)) {
                return;
            }
            try {
                if (rateLimit.args().length > 0) {
                    ParamFlowRule rule = new ParamFlowRule(resource)
                            .setGrade(RuleConstant.FLOW_GRADE_QPS)
                            .setCount(rateLimit.count())
                            .setParamIdx(0)
                            .setDurationInSec(Math.max(1, rateLimit.windowSec()));
                    List<ParamFlowRule> rules = new ArrayList<>(ParamFlowRuleManager.getRules());
                    rules.add(rule);
                    ParamFlowRuleManager.loadRules(rules);
                } else {
                    FlowRule rule = new FlowRule(resource)
                            .setGrade(RuleConstant.FLOW_GRADE_QPS)
                            .setCount(rateLimit.count());
                    List<FlowRule> rules = new ArrayList<>(FlowRuleManager.getRules());
                    rules.add(rule);
                    FlowRuleManager.loadRules(rules);
                }
            } catch (Throwable e) {
                log.info("限流规则注册失败（放行）: {}", e.getMessage());
            }
        }
    }

    /** 选择纳入限流维度的参数值。 */
    private static String[] selectArgs(Method method, Object[] args, String[] selectors) {
        if (selectors.length == 0 || args == null || args.length == 0) {
            return new String[0];
        }
        String[] paramNames = paramNames(method);
        List<String> values = new ArrayList<>();
        for (String selector : selectors) {
            if (selector == null || selector.trim().isEmpty()) {
                continue;
            }
            String sel = selector.trim();
            if ("*".equals(sel)) {
                for (Object arg : args) {
                    values.add(String.valueOf(arg));
                }
                continue;
            }
            int idx = resolveIndex(sel, paramNames);
            if (idx >= 0 && idx < args.length) {
                values.add(String.valueOf(args[idx]));
            }
        }
        return values.toArray(new String[0]);
    }

    private static int resolveIndex(String selector, String[] paramNames) {
        try {
            if ("#".equals(selector.substring(0, 1))) {
                return Integer.parseInt(selector.substring(1));
            }
            if ("p".equalsIgnoreCase(selector.substring(0, 1))) {
                return Integer.parseInt(selector.substring(1));
            }
            return Integer.parseInt(selector);
        } catch (NumberFormatException ignored) {
            // 按参数名
        }
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length; i++) {
                if (paramNames[i].equals(selector)) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static String[] paramNames(Method method) {
        // Java 8 默认无 -parameters，参数名多为 arg0；优先用索引，名字仅作兜底
        try {
            java.lang.reflect.Parameter[] params = method.getParameters();
            String[] names = new String[params.length];
            for (int i = 0; i < params.length; i++) {
                names[i] = params[i].isNamePresent() ? params[i].getName() : ("arg" + i);
            }
            return names;
        } catch (Throwable ignored) {
            return new String[0];
        }
    }

    private static String join(String[] values) {
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            if (sb.length() > 0) {
                sb.append('|');
            }
            sb.append(v == null ? "null" : v);
        }
        return sb.toString();
    }
}
