package com.sharpchf.idc.common;

public class BizException extends RuntimeException {
    public final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public static BizException of(int code, String message) {
        return new BizException(code, message);
    }
}
