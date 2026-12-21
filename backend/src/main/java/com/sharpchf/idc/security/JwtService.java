package com.sharpchf.idc.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sharpchf.idc.common.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class JwtService {
    private final byte[] secret;
    private final long hours;
    private final ObjectMapper json = new ObjectMapper();

    public JwtService(@Value("${idc.jwt-secret}") String secret, @Value("${idc.token-hours:8}") long hours) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.hours = hours;
    }

    public String issue(String account) {
        long exp = Instant.now().getEpochSecond() + hours * 3600;
        String header = b64(Map.of("alg", "HS256", "typ", "JWT"));
        String payload = b64(Map.of("sub", account, "exp", exp));
        String data = header + "." + payload;
        return data + "." + sign(data);
    }

    public String verify(String token) {
        if (token == null || token.isBlank()) {
            throw BizException.of(20001, "未登录或令牌失效");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3 || !sign(parts[0] + "." + parts[1]).equals(parts[2])) {
            throw BizException.of(20001, "未登录或令牌失效");
        }
        try {
            Map<?, ?> payload = json.readValue(Base64.getUrlDecoder().decode(parts[1]), Map.class);
            long exp = ((Number) payload.get("exp")).longValue();
            if (exp < Instant.now().getEpochSecond()) {
                throw BizException.of(20001, "未登录或令牌失效");
            }
            Object sub = payload.get("sub");
            if (sub == null) {
                throw BizException.of(20001, "未登录或令牌失效");
            }
            return String.valueOf(sub);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BizException.of(20001, "未登录或令牌失效");
        }
    }

    public long expiresIn() {
        return hours * 3600;
    }

    private String b64(Map<String, ?> map) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(json.writeValueAsBytes(map));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
