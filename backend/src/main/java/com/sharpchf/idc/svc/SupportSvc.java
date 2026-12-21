package com.sharpchf.idc.svc;

import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.CurrentUser;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SupportSvc {
    private final Db db;

    public SupportSvc(Db db) {
        this.db = db;
    }

    public Timestamp ts(LocalDateTime time) {
        return Timestamp.valueOf(time == null ? Vals.now() : time);
    }

    public Timestamp ts() {
        return ts(Vals.now());
    }

    public void fillNames(List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        boolean needed = false;
        for (Map<String, Object> row : rows) {
            if (row.containsKey("supplierCode") || row.containsKey("customerCode") || row.containsKey("partnerCode") || row.containsKey("targetCode")) {
                needed = true;
                break;
            }
        }
        if (!needed) {
            return;
        }
        Map<String, String> customers = nameMap("SELECT code, name FROM md_customer");
        Map<String, String> suppliers = nameMap("SELECT code, name FROM md_supplier");
        for (int i = 0; i < rows.size(); i++) {
            rows.set(i, withNames(rows.get(i), customers, suppliers));
        }
    }

    private Map<String, String> nameMap(String sql) {
        Map<String, String> names = new HashMap<>();
        for (Map<String, Object> row : db.list(sql)) {
            names.put(String.valueOf(row.get("code")), String.valueOf(row.get("name")));
        }
        return names;
    }

    private Map<String, Object> withNames(Map<String, Object> row, Map<String, String> customers, Map<String, String> suppliers) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            String key = entry.getKey();
            out.put(key, entry.getValue());
            String code = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
            if ("supplierCode".equals(key)) {
                out.put("supplierName", suppliers.getOrDefault(code, ""));
            } else if ("customerCode".equals(key)) {
                out.put("customerName", customers.getOrDefault(code, ""));
            } else if ("partnerCode".equals(key)) {
                out.put("partnerName", partnerName(row, code, customers, suppliers));
            } else if ("targetCode".equals(key)) {
                String type = row.get("targetType") == null ? "" : String.valueOf(row.get("targetType"));
                if ("SUPPLIER".equals(type)) {
                    out.put("targetName", suppliers.getOrDefault(code, ""));
                } else if ("CUSTOMER".equals(type)) {
                    out.put("targetName", customers.getOrDefault(code, ""));
                } else {
                    String name = customers.get(code);
                    out.put("targetName", name != null ? name : suppliers.getOrDefault(code, ""));
                }
            }
        }
        return out;
    }

    private String partnerName(Map<String, Object> row, String code, Map<String, String> customers, Map<String, String> suppliers) {
        String direction = row.get("direction") == null ? "" : String.valueOf(row.get("direction"));
        String partnerType = row.get("partnerType") == null ? "" : String.valueOf(row.get("partnerType"));
        if ("AR".equals(direction) || "IN".equals(direction) || "CUSTOMER".equals(partnerType)) {
            return customers.getOrDefault(code, "");
        }
        if ("AP".equals(direction) || "OUT".equals(direction) || "SUPPLIER".equals(partnerType)) {
            return suppliers.getOrDefault(code, "");
        }
        String customer = customers.get(code);
        return customer != null ? customer : suppliers.getOrDefault(code, "");
    }

    @Transactional
    public String nextNo(String prefix) {
        String key = prefix + Vals.today().format(Vals.COMPACT);
        Integer cur = db.jdbc().query("SELECT seq_value FROM sys_seq WHERE seq_key = ? FOR UPDATE",
                rs -> rs.next() ? rs.getInt(1) : null, key);
        int next = cur == null ? 1 : cur + 1;
        if (cur == null) {
            db.update("INSERT INTO sys_seq(seq_key, seq_value) VALUES (?,?)", key, next);
        } else {
            db.update("UPDATE sys_seq SET seq_value = ? WHERE seq_key = ?", next, key);
        }
        return key + String.format("%04d", next);
    }

    public BigDecimal taxRate() {
        return paramDec("tax_rate", new BigDecimal("0.1300"));
    }

    public int lockDays() {
        return paramDec("lock_days", new BigDecimal("7")).intValue();
    }

    public BigDecimal overReportDefault() {
        return paramDec("over_report_rate", BigDecimal.ZERO);
    }

    public BigDecimal paramDec(String key, BigDecimal dft) {
        Map<String, Object> row = db.one("SELECT param_value FROM sys_param WHERE param_key = ?", key);
        if (row == null || row.get("paramValue") == null) {
            return dft;
        }
        return new BigDecimal(String.valueOf(row.get("paramValue")));
    }

    public String param(String key, String dft) {
        Map<String, Object> row = db.one("SELECT param_value FROM sys_param WHERE param_key = ?", key);
        return row == null || row.get("paramValue") == null ? dft : String.valueOf(row.get("paramValue"));
    }

    public void log(String module, String action, String objectKey, String before, String after) {
        CurrentUser user = Auth.optional();
        db.update("INSERT INTO sys_log(id, user_account, module_name, action_name, object_key, before_text, after_text, ip, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                Ids.next(), user == null ? "" : user.account, module, action, objectKey, before, after, Vals.ip(), ts());
    }

    public void change(String objectKey, String text) {
        CurrentUser user = Auth.optional();
        db.update("INSERT INTO sys_change_log(id, object_key, change_text, operator_account, created_at) VALUES (?,?,?,?,?)",
                Ids.next(), objectKey, text, user == null ? "" : user.account, ts());
    }

    public void scope(StringBuilder sql, List<Object> args, String userCol, String deptCol) {
        CurrentUser user = Auth.get();
        if (user.admin() || "COMPANY".equals(user.scope)) {
            return;
        }
        if ("DEPT".equals(user.scope)) {
            if (user.dept == null) {
                sql.append(" AND 1=0");
                return;
            }
            sql.append(" AND ").append(deptCol).append(" = ?");
            args.add(user.dept);
            return;
        }
        sql.append(" AND ").append(userCol).append(" = ?");
        args.add(user.account);
    }

    public void assertOwn(String createdBy, String dept) {
        CurrentUser user = Auth.get();
        if (user.admin() || "COMPANY".equals(user.scope)) {
            return;
        }
        if ("DEPT".equals(user.scope)) {
            if (dept == null || !dept.equals(user.dept)) {
                throw BizException.of(20003, "该单据不属于本部门");
            }
            return;
        }
        if (createdBy == null || !createdBy.equals(user.account)) {
            throw BizException.of(20003, "该单据不属于本人");
        }
    }

    @Transactional
    public void openFlow(String billType, String billNo, String title) {
        List<Map<String, Object>> nodes = db.list("SELECT * FROM sys_flow_def WHERE bill_type = ? ORDER BY node_no", billType);
        if (nodes.isEmpty()) {
            return;
        }
        Integer pending = db.jdbc().queryForObject(
                "SELECT COUNT(1) FROM sys_flow_instance WHERE bill_type=? AND bill_no=? AND status='PENDING'",
                Integer.class, billType, billNo);
        if (pending != null && pending > 0) {
            return;
        }
        Map<String, Object> first = nodes.get(0);
        for (Map<String, Object> node : nodes) {
            String status = Vals.integer(node.get("nodeNo")) == Vals.integer(first.get("nodeNo")) ? "PENDING" : "WAIT";
            db.update("INSERT INTO sys_flow_instance(id, bill_type, bill_no, node_no, node_name, role_code, status, created_at) VALUES (?,?,?,?,?,?,?,?)",
                    Ids.next(), billType, billNo, Vals.integer(node.get("nodeNo")), node.get("nodeName"), node.get("roleCode"), status, ts());
        }
        notifyRole(String.valueOf(first.get("roleCode")), billType, billNo, title);
    }

    @Transactional
    public void passNode(String billType, String billNo) {
        Map<String, Object> pending = db.one(
                "SELECT * FROM sys_flow_instance WHERE bill_type=? AND bill_no=? AND status='PENDING' ORDER BY node_no LIMIT 1",
                billType, billNo);
        if (pending == null) {
            return;
        }
        CurrentUser user = Auth.get();
        String role = String.valueOf(pending.get("roleCode"));
        if (!user.admin() && !user.has(role)) {
            throw BizException.of(20002, "当前节点须由「" + roleName(role) + "」处理");
        }
        db.update("UPDATE sys_flow_instance SET status='DONE', handler_account=?, action_name='AUDIT', acted_at=? WHERE id=?",
                user.account, ts(), Long.valueOf(String.valueOf(pending.get("id"))));
        doneTodos(billType, billNo);
        Map<String, Object> next = db.one(
                "SELECT * FROM sys_flow_instance WHERE bill_type=? AND bill_no=? AND status='WAIT' ORDER BY node_no LIMIT 1",
                billType, billNo);
        if (next != null) {
            db.update("UPDATE sys_flow_instance SET status='PENDING' WHERE id=?", Long.valueOf(String.valueOf(next.get("id"))));
            notifyRole(String.valueOf(next.get("roleCode")), billType, billNo, "待审批 " + billNo);
        }
    }

    public boolean flowFinished(String billType, String billNo) {
        Integer left = db.jdbc().queryForObject(
                "SELECT COUNT(1) FROM sys_flow_instance WHERE bill_type=? AND bill_no=? AND status IN ('PENDING','WAIT')",
                Integer.class, billType, billNo);
        return left == null || left == 0;
    }

    public void notifyRole(String roleCode, String billType, String billNo, String title) {
        List<Map<String, Object>> users = db.list(
                "SELECT u.account FROM sys_user u JOIN sys_user_role r ON r.user_id=u.id WHERE u.status='ENABLED' AND (r.role_code=? OR r.role_code='ADMIN')",
                roleCode);
        for (Map<String, Object> user : users) {
            String account = String.valueOf(user.get("account"));
            db.update("INSERT INTO sys_todo(id, user_account, bill_type, bill_no, title, status, created_at) VALUES (?,?,?,?,?,'OPEN',?)",
                    Ids.next(), account, billType, billNo, title, ts());
            db.update("INSERT INTO sys_message(id, user_account, title, content, read_flag, created_at) VALUES (?,?,?,?,FALSE,?)",
                    Ids.next(), account, title, "单据 " + billNo + " 待处理", ts());
        }
    }

    public void doneTodos(String billType, String billNo) {
        db.update("UPDATE sys_todo SET status='DONE', done_at=? WHERE bill_type=? AND bill_no=? AND status='OPEN'",
                ts(), billType, billNo);
    }

    public void tell(String account, String title, String content) {
        if (account == null || account.isBlank()) {
            return;
        }
        db.update("INSERT INTO sys_message(id, user_account, title, content, read_flag, created_at) VALUES (?,?,?,?,FALSE,?)",
                Ids.next(), account, title, content, ts());
    }

    public Map<String, Object> mustMaterial(String code) {
        Map<String, Object> row = db.one("SELECT * FROM md_material WHERE code=? AND deleted=FALSE", code);
        if (row == null || !"ENABLED".equals(row.get("status"))) {
            throw BizException.of(10001, "物料不存在或已停用：" + code);
        }
        return row;
    }

    public Map<String, Object> mustSupplier(String code) {
        Map<String, Object> row = db.one("SELECT * FROM md_supplier WHERE code=? AND deleted=FALSE", code);
        if (row == null || !"ENABLED".equals(row.get("status"))) {
            throw BizException.of(10001, "供应商不存在或已停用：" + code);
        }
        if (SupportSvc.flag(row.get("blacklist"))) {
            throw BizException.of(10001, "供应商已列入黑名单：" + code);
        }
        return row;
    }

    public Map<String, Object> mustCustomer(String code) {
        Map<String, Object> row = db.one("SELECT * FROM md_customer WHERE code=? AND deleted=FALSE", code);
        if (row == null || !"ENABLED".equals(row.get("status"))) {
            throw BizException.of(10001, "客户不存在或已停用：" + code);
        }
        return row;
    }

    public Map<String, Object> mustWarehouse(String code) {
        Map<String, Object> row = db.one("SELECT * FROM md_warehouse WHERE code=? AND deleted=FALSE", code);
        if (row == null || !"ENABLED".equals(row.get("status"))) {
            throw BizException.of(10001, "仓库不存在或已停用：" + code);
        }
        return row;
    }

    public static boolean flag(Object v) {
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof Number n) {
            return n.intValue() != 0;
        }
        return "true".equalsIgnoreCase(String.valueOf(v)) || "1".equals(String.valueOf(v));
    }

    public void requireState(String status, String action) {
        boolean ok = switch (action) {
            case "SUBMIT" -> "DRAFT".equals(status);
            case "WITHDRAW" -> "SUBMITTED".equals(status);
            case "AUDIT" -> "SUBMITTED".equals(status) || "AUDIT1".equals(status);
            case "UNAUDIT" -> "AUDITED".equals(status);
            case "VOID" -> "SUBMITTED".equals(status) || "AUDITED".equals(status) || "AUDIT1".equals(status);
            case "CLOSE" -> "AUDITED".equals(status);
            default -> false;
        };
        if (!ok) {
            throw BizException.of(30003, "单据状态「" + statusName(status) + "」不允许执行「" + actionName(action) + "」");
        }
    }

    public static String statusName(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "SUBMITTED" -> "已提交";
            case "AUDIT1" -> "一级已审";
            case "AUDITED" -> "已审核";
            case "CLOSED" -> "已关闭";
            case "VOIDED" -> "已作废";
            default -> status;
        };
    }

    public static String actionName(String action) {
        return switch (action) {
            case "SUBMIT" -> "提交";
            case "WITHDRAW" -> "撤回";
            case "AUDIT" -> "审核";
            case "UNAUDIT" -> "反审核";
            case "VOID" -> "作废";
            case "CLOSE" -> "关闭";
            default -> action;
        };
    }

    private String roleName(String code) {
        Map<String, Object> row = db.one("SELECT name FROM sys_role WHERE code=?", code);
        return row == null ? code : String.valueOf(row.get("name"));
    }

    public LocalDate plusDays(LocalDate date, int days) {
        return date.plusDays(days);
    }

    public List<Object> args() {
        return new ArrayList<>();
    }
}
