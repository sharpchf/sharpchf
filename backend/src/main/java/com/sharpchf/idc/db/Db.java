package com.sharpchf.idc.db;

import com.sharpchf.idc.common.Rows;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class Db {
    private final JdbcTemplate jdbc;

    public Db(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public JdbcTemplate jdbc() {
        return jdbc;
    }

    public List<Map<String, Object>> list(String sql, Object... args) {
        return Rows.camelList(jdbc.queryForList(sql, args));
    }

    public Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = list(sql, args);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int update(String sql, Object... args) {
        return jdbc.update(sql, args);
    }

    public Map<String, Object> page(String select, String fromWhere, String orderBy, int pageNum, int pageSize, List<Object> args) {
        Long total = jdbc.queryForObject("SELECT COUNT(1) " + fromWhere, Long.class, args.toArray());
        List<Object> pageArgs = new java.util.ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1L) * pageSize);
        List<Map<String, Object>> rows = list(select + " " + fromWhere + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?", pageArgs.toArray());
        return Rows.page(total == null ? 0 : total, pageNum, pageSize, rows);
    }
}
