package com.jscm.yxtyg.exception;

/**
 * 不支持的文件类型异常
 */
public class InvalidFileTypeException extends RuntimeException {

    public InvalidFileTypeException(String message) {
        super(message);
    }
}
