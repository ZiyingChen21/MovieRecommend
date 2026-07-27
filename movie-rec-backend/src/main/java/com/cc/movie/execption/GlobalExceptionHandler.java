package com.cc.movie.execption;

import com.cc.movie.common.R;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器。
 *
 * <p>负责统一封装参数校验异常、业务异常以及大模型调用异常，
 * 避免将底层异常细节直接暴露给前端。</p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 处理请求参数校验异常。
     *
     * @param e 参数校验异常
     * @return 统一错误响应
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public R<String> handlerValidationException(MethodArgumentNotValidException e) {
        BindingResult bindingResult = e.getBindingResult();
        StringBuilder errMsg = new StringBuilder();

        for (FieldError fieldError : bindingResult.getFieldErrors()) {
            errMsg.append(fieldError.getDefaultMessage()).append("; ");
        }
        log.warn("参数校验失败: {}", errMsg);
        return R.error(errMsg.toString());
    }

    /**
     * 统一处理大模型调用异常。
     *
     * @param e 大模型调用异常
     * @return 统一错误响应
     */
    @ExceptionHandler(LlmInvokeException.class)
    public R<String> handlerLlmInvokeException(LlmInvokeException e) {
        log.error("大模型调用异常: {}", e.getMessage(), e);
        return R.error("大模型服务暂时不可用，请稍后重试");
    }

    /**
     * 处理业务运行时异常。
     *
     * @param e 业务异常
     * @return 统一错误响应
     */
    @ExceptionHandler(RuntimeException.class)
    public R<String> handlerRuntimeException(RuntimeException e) {
        log.warn("业务异常拦截: {}", e.getMessage(), e);
        return R.error(e.getMessage());
    }

    /**
     * 处理未分类系统异常。
     *
     * @param e 系统异常
     * @return 统一错误响应
     */
    @ExceptionHandler(Exception.class)
    public R<String> handleException(Exception e) {
        log.error("系统发生异常", e);
        return R.error("服务器开小差了，请稍后再试");
    }
}
