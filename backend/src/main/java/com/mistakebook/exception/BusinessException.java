package com.mistakebook.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 业务异常 - 携带 HTTP 状态码，由全局异常处理器统一转换
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(HttpStatus status, String message) {
        super(message);
        this.code = status.value();
    }

    public static BusinessException notFound(String message) {
        return new BusinessException(HttpStatus.NOT_FOUND, message);
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(HttpStatus.FORBIDDEN, message);
    }

    public static BusinessException badRequest(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, message);
    }
}
