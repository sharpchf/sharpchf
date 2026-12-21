package com.sharpchf.idc.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class Vals {
    public static final ZoneId ZONE = ZoneId.of("GMT+8");
    public static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    public static final DateTimeFormatter COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private Vals() {}

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static String str(Map<String, ?> body, String key) {
        if (body == null) {
            return null;
        }
        Object v = body.get(key);
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equals(s) ? null : s;
    }

    public static String req(Map<String, ?> body, String key, String label) {
        String s = str(body, key);
        if (s == null) {
            throw BizException.of(10001, label + "不能为空");
        }
        return s;
    }

    public static BigDecimal num(Object v, String label, int scale, boolean required) {
        if (v == null || String.valueOf(v).isBlank()) {
            if (!required) {
                return null;
            }
            throw BizException.of(10001, label + "不能为空");
        }
        BigDecimal n;
        try {
            n = new BigDecimal(String.valueOf(v).trim());
        } catch (NumberFormatException ex) {
            throw BizException.of(10001, label + "格式错误");
        }
        if (n.stripTrailingZeros().scale() > scale) {
            throw BizException.of(10002, label + "小数位不得超过 " + scale + " 位");
        }
        return n.setScale(scale, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal qty(Object v, String label) {
        BigDecimal n = num(v, label, 4, true);
        if (n.signum() <= 0) {
            throw BizException.of(10001, label + "必须大于 0");
        }
        return n;
    }

    public static BigDecimal qtyAllowZero(Object v, String label) {
        BigDecimal n = num(v, label, 4, true);
        if (n.signum() < 0) {
            throw BizException.of(10001, label + "不能为负");
        }
        return n;
    }

    public static BigDecimal price(Object v, String label) {
        BigDecimal n = num(v, label, 6, true);
        if (n.signum() < 0) {
            throw BizException.of(10001, label + "不能为负");
        }
        return n;
    }

    public static BigDecimal money(BigDecimal qty, BigDecimal taxPrice) {
        return qty.multiply(taxPrice).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal taxPrice(BigDecimal price, BigDecimal taxRate) {
        return price.multiply(BigDecimal.ONE.add(taxRate)).setScale(6, RoundingMode.HALF_UP);
    }

    public static LocalDate date(Object v, String label) {
        if (v == null || String.valueOf(v).isBlank()) {
            throw BizException.of(10001, label + "不能为空");
        }
        try {
            return LocalDate.parse(String.valueOf(v).trim(), DAY);
        } catch (DateTimeParseException ex) {
            throw BizException.of(10001, label + "日期格式应为 yyyy-MM-dd");
        }
    }

    public static LocalDate dateOpt(Object v, String label) {
        if (v == null || String.valueOf(v).isBlank()) {
            return null;
        }
        return date(v, label);
    }

    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> items(Map<String, ?> body) {
        Object v = body.get("items");
        if (!(v instanceof List<?> list) || list.isEmpty()) {
            throw BizException.of(10001, "明细至少一行");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object row : list) {
            if (!(row instanceof Map<?, ?> map)) {
                throw BizException.of(10001, "明细格式错误");
            }
            out.add((Map<String, Object>) map);
        }
        return out;
    }

    public static int pageNum(String v) {
        int n = parseInt(v, 1);
        return Math.max(n, 1);
    }

    public static int pageSize(String v) {
        int n = parseInt(v, 20);
        if (n < 1) {
            return 20;
        }
        return Math.min(n, 200);
    }

    public static String orderDir(String v) {
        return "asc".equalsIgnoreCase(v) ? "ASC" : "DESC";
    }

    private static int parseInt(String v, int dft) {
        if (v == null || v.isBlank()) {
            return dft;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException ex) {
            throw BizException.of(10001, "分页参数格式错误");
        }
    }

    public static void requireListScope(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return;
            }
        }
        throw BizException.of(10003, "列表查询须携带期间或组织条件");
    }

    public static void remark(String remark) {
        if (remark != null && remark.length() > 200) {
            throw BizException.of(10001, "备注长度不能超过 200");
        }
    }

    public static String ip() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return "";
        }
        HttpServletRequest req = attrs.getRequest();
        String fwd = req.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            return fwd.split(",")[0].trim();
        }
        return req.getRemoteAddr() == null ? "" : req.getRemoteAddr();
    }

    public static String client(Map<String, ?> body, HttpServletRequest req) {
        String c = body == null ? null : str(body, "client");
        if (c == null && req != null) {
            c = req.getHeader("X-Client");
        }
        if (c == null || c.isBlank()) {
            return "PC";
        }
        c = c.trim().toUpperCase();
        if (!"PC".equals(c) && !"MOBILE".equals(c)) {
            throw BizException.of(10001, "client 只能为 PC 或 MOBILE");
        }
        return c;
    }

    public static BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(4, RoundingMode.UNNECESSARY) : v;
    }

    public static BigDecimal dec(Object v) {
        if (v == null) {
            return BigDecimal.ZERO;
        }
        if (v instanceof BigDecimal b) {
            return b;
        }
        if (v instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        return new BigDecimal(String.valueOf(v));
    }

    public static int integer(Object v) {
        if (v == null) {
            return 0;
        }
        if (v instanceof Number n) {
            return n.intValue();
        }
        return Integer.parseInt(String.valueOf(v));
    }

    public static String text(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
