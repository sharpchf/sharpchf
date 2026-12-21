package com.sharpchf.idc.common;

import java.math.BigDecimal;
import java.sql.Clob;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Rows {
    private Rows() {}

    public static List<Map<String, Object>> camelList(List<Map<String, Object>> rows) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            out.add(camel(row));
        }
        return out;
    }

    public static Map<String, Object> camel(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (row == null) {
            return out;
        }
        for (Map.Entry<String, Object> e : row.entrySet()) {
            String key = camelKey(e.getKey());
            out.put(key, norm(key, e.getValue()));
        }
        return out;
    }

    private static String camelKey(String raw) {
        String s = raw.toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder();
        boolean up = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '_') {
                up = true;
                continue;
            }
            b.append(up ? Character.toUpperCase(c) : c);
            up = false;
        }
        return b.toString();
    }

    private static Object norm(String key, Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Timestamp ts) {
            return ts.toLocalDateTime().format(Vals.DT);
        }
        if (v instanceof LocalDateTime ldt) {
            return ldt.format(Vals.DT);
        }
        if (v instanceof Date d) {
            return d.toLocalDate().format(Vals.DAY);
        }
        if (v instanceof LocalDate ld) {
            return ld.format(Vals.DAY);
        }
        if (v instanceof Clob clob) {
            try {
                return clob.getSubString(1, (int) clob.length());
            } catch (Exception ex) {
                return null;
            }
        }
        if ((key.equals("id") || key.endsWith("Id")) && v instanceof Number n) {
            return n.toString();
        }
        if (v instanceof BigDecimal b) {
            return b;
        }
        return v;
    }

    public static Map<String, Object> page(long total, int pageNum, int pageSize, List<Map<String, Object>> list) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("pageNum", pageNum);
        data.put("pageSize", pageSize);
        data.put("list", list);
        return data;
    }
}
