package com.sharpchf.idc.common;

public record ApiResult(int code, String message, Object data, String traceId) {
    public static ApiResult ok(Object data) {
        return new ApiResult(0, "ok", data, Trace.id());
    }

    public static ApiResult fail(int code, String message) {
        return new ApiResult(code, message, null, Trace.id());
    }
}
