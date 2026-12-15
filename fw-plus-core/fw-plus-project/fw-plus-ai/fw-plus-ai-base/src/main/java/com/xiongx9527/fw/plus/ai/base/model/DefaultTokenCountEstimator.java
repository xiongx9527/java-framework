package com.xiongx9527.fw.plus.ai.base.model;

/**
 * 通用 token 估算器：对齐 LangChain4j 1.x {@code TokenCountEstimator} 的公共实现。
 *
 * <p>不依赖任何厂商词表：拉丁系按每 4 字符约 1 token 估算，CJK 按每字符约 1 token 估算，
 * 空白不计。各模型分词差异由业务注入真实实现覆盖，窗口策略本身不变。</p>
 */
public final class DefaultTokenCountEstimator implements TokenCountEstimator {

    private static final DefaultTokenCountEstimator INSTANCE = new DefaultTokenCountEstimator();

    private DefaultTokenCountEstimator() {
    }

    public static DefaultTokenCountEstimator getInstance() {
        return INSTANCE;
    }

    @Override
    public int estimate(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int cjk = 0;
        int other = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c)) {
                continue;
            }
            if (isCjk(c)) {
                cjk++;
            } else {
                other++;
            }
        }
        return cjk + (other + 3) / 4;
    }

    private static boolean isCjk(char c) {
        return (c >= 0x4E00 && c <= 0x9FFF)    // CJK 统一表意文字
                || (c >= 0x3400 && c <= 0x4DBF)  // CJK 扩展 A
                || (c >= 0x3040 && c <= 0x30FF)  // 日文假名
                || (c >= 0xAC00 && c <= 0xD7AF); // 韩文音节
    }
}
