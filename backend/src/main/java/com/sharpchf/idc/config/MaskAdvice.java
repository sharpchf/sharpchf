package com.sharpchf.idc.config;

import com.sharpchf.idc.common.ApiResult;
import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.CurrentUser;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestControllerAdvice
public class MaskAdvice implements ResponseBodyAdvice<Object> {
    @Override
    public boolean supports(@NonNull MethodParameter returnType, @NonNull Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(@Nullable Object body, @NonNull MethodParameter returnType, @NonNull MediaType selectedContentType,
                                  @NonNull Class<? extends HttpMessageConverter<?>> selectedConverterType, @NonNull ServerHttpRequest request,
                                  @NonNull ServerHttpResponse response) {
        CurrentUser user = Auth.optional();
        if (user != null && !user.priceVisible && body instanceof ApiResult result) {
            mask(result.data());
        }
        return body;
    }

    @SuppressWarnings("unchecked")
    private void mask(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> raw = (Map<Object, Object>) map;
            for (Map.Entry<Object, Object> entry : raw.entrySet()) {
                String key = String.valueOf(entry.getKey());
                String lower = key.toLowerCase(Locale.ROOT);
                if (lower.contains("amount") || lower.contains("price") || lower.equals("creditlimit")) {
                    if (entry.getValue() != null) {
                        entry.setValue("****");
                    }
                } else {
                    mask(entry.getValue());
                }
            }
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                mask(item);
            }
        }
    }
}
