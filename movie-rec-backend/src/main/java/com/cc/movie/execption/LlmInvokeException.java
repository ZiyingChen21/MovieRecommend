package com.cc.movie.execption;

/**
 * 大模型调用异常。
 *
 * <p>用于统一封装 DeepSeek/LangChain4j 调用过程中的超时、认证失败、
 * 限流或第三方服务不可用等异常，便于在全局异常处理器中统一返回。</p>
 */
public class LlmInvokeException extends RuntimeException {

    public LlmInvokeException(String message) {
        super(message);
    }

    public LlmInvokeException(String message, Throwable cause) {
        super(message, cause);
    }
}
