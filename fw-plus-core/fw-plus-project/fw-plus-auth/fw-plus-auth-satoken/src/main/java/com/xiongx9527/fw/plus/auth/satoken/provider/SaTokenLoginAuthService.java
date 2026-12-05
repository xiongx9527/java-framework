package com.xiongx9527.fw.plus.auth.satoken.provider;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpUtil;
import com.xiongx9527.fw.plus.auth.core.AuthPrincipal;
import com.xiongx9527.fw.plus.auth.core.AuthRequest;
import com.xiongx9527.fw.plus.auth.core.AuthService;
import com.xiongx9527.fw.plus.auth.core.AuthHeaderExtractor;

import java.util.Collections;

/**
 * Sa-Token 登录 token 认证：校验既有登录态（{@code StpUtil.getLoginIdByToken}），
 * 不签发令牌、不保存凭据。
 * <p>
 * 凭据读取：Sa-Token tokenName header（默认 {@code satoken}，取 {@code SaManager.getConfig()}），
 * 其次 {@code Authorization: Bearer}。登录态 token 不携带 scopes，认证主体 scopes 为空集。
 * </p>
 */
public class SaTokenLoginAuthService implements AuthService {

    @Override
    public AuthPrincipal authenticate(AuthRequest request) {
        try {
            String token = loginToken(request);
            if (token == null) {
                return AuthPrincipal.ANONYMOUS;
            }
            Object loginId = StpUtil.getLoginIdByToken(token);
            if (loginId == null) {
                return AuthPrincipal.ANONYMOUS;
            }
            String subject = String.valueOf(loginId);
            if (subject.trim().isEmpty()) {
                return AuthPrincipal.ANONYMOUS;
            }
            // 认证通过后把登录态落到当前请求上下文，使后续执行体（如 MCP 工具方法）能经
            // CurrentUserService/StpUtil 取到当前用户；tools/call 与认证在同一请求线程同步执行。
            // 非 HTTP 线程（如 WS/Knowledge）可能没有 Sa-Token 上下文，落失败不影响认证结论。
            try {
                StpUtil.setTokenValue(token);
            } catch (RuntimeException ignored) {
            }
            return new AuthPrincipal(subject, Collections.<String>emptySet());
        } catch (RuntimeException e) {
            // 无效 token、Sa-Token 未初始化等一律 fail-closed
            return AuthPrincipal.ANONYMOUS;
        }
    }

    private String loginToken(AuthRequest request) {
        String tokenName = StpUtil.getTokenName();
        String token = stripPrefix(AuthHeaderExtractor.header(request, tokenName));
        if (token == null && tokenName != null && !"satoken".equalsIgnoreCase(tokenName)) {
            token = stripPrefix(AuthHeaderExtractor.header(request, "satoken"));
        }
        if (token == null) {
            token = AuthHeaderExtractor.bearerToken(request);
        }
        return token;
    }

    /**
     * 剥离 sa-token 的 token-prefix（如 {@code Bearer}）前缀。
     * tokenName header 与 Authorization header 一样可能带前缀（OAuth 标准客户端即如此），
     * 不剥离会把 "Bearer xxx" 整体当 token 反查导致 401。口径与 OAuthServerController.stripBearer 一致。
     */
    private static String stripPrefix(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String v = value.trim();
        String prefix = SaManager.getConfig().getTokenPrefix();
        if (prefix != null && !prefix.isEmpty()
                && v.regionMatches(true, 0, prefix + " ", 0, prefix.length() + 1)) {
            v = v.substring(prefix.length() + 1).trim();
        }
        return v.isEmpty() ? null : v;
    }
}