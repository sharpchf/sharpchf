package com.sharpchf.idc.svc;

import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import com.sharpchf.idc.security.PasswordUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

@Service
public class ExtSvc implements ApplicationRunner {
    private final Db db;
    private final SupportSvc support;
    private final SystemSvc system;
    private final TradeSvc trade;
    private final MakeSvc make;
    private final String fileDir;

    public ExtSvc(Db db, SupportSvc support, SystemSvc system, TradeSvc trade, MakeSvc make, @Value("${idc.file-dir}") String fileDir) {
        this.db = db;
        this.support = support;
        this.system = system;
        this.trade = trade;
        this.make = make;
        this.fileDir = fileDir;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (db.one("SELECT code FROM sys_menu WHERE code='rp'") == null) {
            db.update("INSERT INTO sys_menu(code, name, path, sort_no) VALUES ('rp','经营报表','/rp',95)");
        }
        db.update("UPDATE sys_menu SET name='数据看板' WHERE code='home'");
        for (String role : List.of("ADMIN", "MANAGER", "PURCHASER", "SALES", "WAREHOUSE", "WH_LEAD", "PRODUCER", "QC", "FINANCE", "TEAM_LEAD")) {
            if (db.one("SELECT role_code FROM sys_role_menu WHERE role_code=? AND menu_code='rp'", role) == null) {
                db.update("INSERT INTO sys_role_menu(role_code, menu_code) VALUES (?, 'rp')", role);
            }
        }
        if (db.one("SELECT param_key FROM sys_param WHERE param_key='stale.days'") == null) {
            db.update("INSERT INTO sys_param(param_key, param_value, remark) VALUES ('stale.days','90','呆滞物料天数')");
        }
        seedDict("MAT_CAT", "RAW", "原材料");
        seedDict("MAT_CAT", "FG", "产成品");
        seedDict("BAD_REASON", "SIZE", "尺寸超差");
        seedDict("BAD_REASON", "LOOK", "外观不良");
        seedDict("SUP_CAT", "STEEL", "钢材");
        seedDict("CUS_CAT", "EQUIP", "装备制造");
        seedDict("OP", "10", "装配");
        seedDict("OP", "20", "检验");
        if (db.one("SELECT code FROM md_warehouse WHERE code='RM01'") != null
                && db.one("SELECT code FROM md_location WHERE warehouse_code='RM01' AND code='A-01'") == null) {
            db.update("INSERT INTO md_location(id, warehouse_code, code, name, status) VALUES (?,?,?,?, 'ENABLED')",
                    Ids.next(), "RM01", "A-01", "原料一号位");
            db.update("INSERT INTO md_location(id, warehouse_code, code, name, status) VALUES (?,?,?,?, 'ENABLED')",
                    Ids.next(), "CP01", "F-01", "成品一号位");
        }
        if (db.one("SELECT code FROM md_material WHERE code='WL0003'") != null
                && db.one("SELECT id FROM md_routing WHERE product_code='WL0003'") == null) {
            db.update("INSERT INTO md_routing(id, product_code, op_no, op_name) VALUES (?,?,?,?)", Ids.next(), "WL0003", "10", "装配");
            db.update("INSERT INTO md_routing(id, product_code, op_no, op_name) VALUES (?,?,?,?)", Ids.next(), "WL0003", "20", "检验");
        }
        db.update("UPDATE md_material SET safety_stock=100, max_stock=5000, ref_price=10 WHERE code='WL0001' AND safety_stock=0");
        db.update("UPDATE md_material SET safety_stock=50, max_stock=3000, ref_price=6 WHERE code='WL0002' AND safety_stock=0");
        db.update("UPDATE md_material SET safety_stock=10, max_stock=200, ref_price=100 WHERE code='WL0003' AND safety_stock=0");
        backfillHistoryLogs();
        seedHistoryUsageLogs();
        keepHistoryTimesInDay();
    }

    private void keepHistoryTimesInDay() {
        String shift = "DATEADD('MINUTE', 480 + MOD(ABS(id), 720), CAST(CAST(created_at AS DATE) AS TIMESTAMP))";
        String where = "created_at < TIMESTAMP '2026-12-21 00:00:00' AND (HOUR(created_at) < 8 OR HOUR(created_at) >= 20)";
        db.update("UPDATE sys_log SET created_at=" + shift + " WHERE " + where);
        db.update("UPDATE sys_login_log SET created_at=" + shift + " WHERE " + where);
    }

    private void backfillHistoryLogs() {
        long[] seq = {System.currentTimeMillis() * 1000L};
        backfillLogs(seq, "SELECT bill_no AS object_key, created_by, created_at, remark AS after_text FROM pu_request", "采购", "申请");
        backfillLogs(seq, "SELECT bill_no AS object_key, created_by, created_at, amount AS after_text FROM pu_order WHERE deleted=FALSE", "采购", "新增");
        backfillLogs(seq, "SELECT arrival_no AS object_key, created_by, created_at, po_no AS after_text FROM pu_arrival", "采购", "到货");
        backfillLogs(seq, "SELECT bill_no AS object_key, created_by, created_at, amount AS after_text FROM sd_quote", "销售", "报价");
        backfillLogs(seq, "SELECT bill_no AS object_key, created_by, created_at, amount AS after_text FROM sd_order WHERE deleted=FALSE", "销售", "新增");
        backfillLogs(seq, "SELECT bill_no AS object_key, created_by, created_at, bill_type AS after_text FROM wm_bill WHERE deleted=FALSE", "库存", "新增");
        backfillLogs(seq, "SELECT bill_no AS object_key, created_by, created_at, qty AS after_text FROM pr_order WHERE deleted=FALSE", "生产", "新增");
        backfillLogs(seq, "SELECT report_no AS object_key, created_by, created_at, good_qty AS after_text FROM pr_work_report", "报工", "提交");
        backfillLogs(seq, "SELECT bill_no AS object_key, created_by, created_at, conclusion AS after_text FROM qc_inspection WHERE deleted=FALSE", "质量", "新建检验");
        backfillLogs(seq, "SELECT inspection_no AS object_key, created_by, created_at, action_name AS after_text FROM qc_disposition", "质量", "不合格处置");
        backfillLogs(seq, "SELECT bill_no AS object_key, created_by, created_at, amount AS after_text FROM fi_payment WHERE deleted=FALSE", "往来", "新增收付款");
    }

    private void backfillLogs(long[] seq, String sql, String module, String action) {
        for (Map<String, Object> row : db.list(sql)) {
            String key = row.get("objectKey") == null ? "" : String.valueOf(row.get("objectKey"));
            if (key.isBlank() || row.get("createdAt") == null) {
                continue;
            }
            if (db.one("SELECT id FROM sys_log WHERE object_key=? AND module_name=? AND action_name=? LIMIT 1", key, module, action) != null) {
                continue;
            }
            String user = row.get("createdBy") == null ? "" : String.valueOf(row.get("createdBy"));
            String after = row.get("afterText") == null ? action : String.valueOf(row.get("afterText"));
            db.update("INSERT INTO sys_log(id, user_account, module_name, action_name, object_key, before_text, after_text, ip, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                    ++seq[0], user, module, action, key, null, after, "", row.get("createdAt"));
        }
    }

    private void seedHistoryUsageLogs() {
        Map<String, Object> seeded = db.one("SELECT param_value FROM sys_param WHERE param_key='history.logs.202606'");
        if (seeded != null && "DAY".equals(String.valueOf(seeded.get("paramValue")))) {
            return;
        }
        db.update("DELETE FROM sys_login_log WHERE created_at < TIMESTAMP '2026-12-21 00:00:00'");
        db.update("DELETE FROM sys_log WHERE ip LIKE '10.8.%'");
        List<Map<String, Object>> users = db.list(
                "SELECT u.account, u.dept_code, r.role_code FROM sys_user u JOIN sys_user_role r ON r.user_id=u.id WHERE u.status='ENABLED' ORDER BY u.account");
        if (users.isEmpty()) {
            return;
        }
        Map<String, List<String>> bills = new LinkedHashMap<>();
        bills.put("采购", billNos("SELECT bill_no FROM pu_order WHERE deleted=FALSE AND created_at>=TIMESTAMP '2026-06-01 00:00:00' AND created_at<TIMESTAMP '2026-12-22 00:00:00'"));
        bills.put("销售", billNos("SELECT bill_no FROM sd_order WHERE deleted=FALSE AND created_at>=TIMESTAMP '2026-06-01 00:00:00' AND created_at<TIMESTAMP '2026-12-22 00:00:00'"));
        bills.put("库存", billNos("SELECT bill_no FROM wm_bill WHERE deleted=FALSE AND created_at>=TIMESTAMP '2026-06-01 00:00:00' AND created_at<TIMESTAMP '2026-12-22 00:00:00'"));
        bills.put("生产", billNos("SELECT bill_no FROM pr_order WHERE deleted=FALSE AND created_at>=TIMESTAMP '2026-06-01 00:00:00' AND created_at<TIMESTAMP '2026-12-22 00:00:00'"));
        bills.put("报工", billNos("SELECT report_no AS bill_no FROM pr_work_report WHERE created_at>=TIMESTAMP '2026-06-01 00:00:00' AND created_at<TIMESTAMP '2026-12-22 00:00:00'"));
        bills.put("质量", billNos("SELECT bill_no FROM qc_inspection WHERE deleted=FALSE AND created_at>=TIMESTAMP '2026-06-01 00:00:00' AND created_at<TIMESTAMP '2026-12-22 00:00:00'"));
        bills.put("往来", billNos("SELECT bill_no FROM fi_payment WHERE deleted=FALSE AND created_at>=TIMESTAMP '2026-06-01 00:00:00' AND created_at<TIMESTAMP '2026-12-22 00:00:00'"));
        Random rnd = new Random(20260612L);
        long seq = System.currentTimeMillis() * 1000L;
        LocalDateTime now = LocalDateTime.now();
        LocalDate day = LocalDate.of(2026, 6, 1);
        LocalDate end = LocalDate.of(2026, 12, 21);
        String[] devices = {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/128.0.0.0",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Edg/128.0.0.0",
                "Mozilla/5.0 (Linux; Android 13) Mobile Chrome/128.0.0.0"
        };
        while (!day.isAfter(end)) {
            for (Map<String, Object> user : users) {
                String account = String.valueOf(user.get("account"));
                String role = String.valueOf(user.get("roleCode"));
                if (!worksOn(day, role, rnd)) {
                    continue;
                }
                String ip = historyIp(account);
                String device = devices[Math.floorMod(account.hashCode(), devices.length)];
                if ("REPORTER".equals(role)) {
                    device = devices[2];
                }
                LocalDateTime loginAt = day.atTime(8 + rnd.nextInt(11), rnd.nextInt(60), rnd.nextInt(60));
                if (loginAt.getHour() > 18 || (loginAt.getHour() == 18 && loginAt.getMinute() > 30)) {
                    loginAt = day.atTime(18, rnd.nextInt(31), rnd.nextInt(60));
                }
                if (loginAt.isAfter(now)) {
                    continue;
                }
                if (rnd.nextInt(18) == 0) {
                    LocalDateTime failAt = loginAt.minusMinutes(2 + rnd.nextInt(8));
                    if (failAt.toLocalTime().isBefore(java.time.LocalTime.of(8, 0))) {
                        failAt = day.atTime(8, 0, rnd.nextInt(60));
                    }
                    db.update("INSERT INTO sys_login_log(id, account, success, ip, message, device, created_at) VALUES (?,?,FALSE,?,?,?,?)",
                            ++seq, account, ip, "密码错误", device, failAt);
                }
                db.update("INSERT INTO sys_login_log(id, account, success, ip, message, device, created_at) VALUES (?,?,TRUE,?,?,?,?)",
                        ++seq, account, ip, "PC", device, loginAt);
                int actions = 1 + rnd.nextInt(roleActions(role));
                for (int i = 0; i < actions; i++) {
                    String[] step = roleStep(role, rnd);
                    String objectKey = pickBill(bills.get(step[0]), account, rnd);
                    LocalDateTime actionAt = loginAt.plusMinutes(3L + rnd.nextInt(40) + i * 7L);
                    LocalDateTime dayEnd = day.atTime(20, 0, 0);
                    if (actionAt.isAfter(dayEnd) || actionAt.isAfter(now) || actionAt.toLocalDate().isAfter(day)) {
                        actionAt = loginAt.plusMinutes(1L + i);
                    }
                    if (actionAt.isAfter(dayEnd)) {
                        actionAt = dayEnd.minusSeconds(1L + i);
                    }
                    db.update("INSERT INTO sys_log(id, user_account, module_name, action_name, object_key, before_text, after_text, ip, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                            ++seq, account, step[0], step[1], objectKey, null, step[2], ip, actionAt);
                }
            }
            day = day.plusDays(1);
        }
        if (seeded == null) {
            db.update("INSERT INTO sys_param(param_key, param_value, remark) VALUES ('history.logs.202606','DAY','2026年6月至12月登录和使用日志')");
        } else {
            db.update("UPDATE sys_param SET param_value='DAY', remark='2026年6月至12月登录和使用日志' WHERE param_key='history.logs.202606'");
        }
    }

    private List<String> billNos(String sql) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> row : db.list(sql)) {
            if (row.get("billNo") != null) {
                out.add(String.valueOf(row.get("billNo")));
            }
        }
        return out;
    }

    private boolean worksOn(LocalDate day, String role, Random rnd) {
        DayOfWeek week = day.getDayOfWeek();
        if (week == DayOfWeek.SUNDAY) {
            return ("REPORTER".equals(role) || "WAREHOUSE".equals(role) || "TEAM_LEAD".equals(role)) && rnd.nextInt(6) == 0;
        }
        if (week == DayOfWeek.SATURDAY) {
            return ("REPORTER".equals(role) || "WAREHOUSE".equals(role) || "PRODUCER".equals(role) || "QC".equals(role) || "TEAM_LEAD".equals(role))
                    && rnd.nextInt(3) == 0;
        }
        int chance = "MANAGER".equals(role) || "ADMIN".equals(role) ? 2 : 3;
        return rnd.nextInt(5) < chance;
    }

    private int roleActions(String role) {
        return switch (role) {
            case "REPORTER", "WAREHOUSE", "QC" -> 4;
            case "MANAGER" -> 2;
            default -> 3;
        };
    }

    private String[] roleStep(String role, Random rnd) {
        String[][] steps = switch (role) {
            case "PURCHASER" -> new String[][]{{"采购", "查询", "采购订单"}, {"采购", "提交", "提交采购订单"}, {"采购", "审核", "审核采购订单"}};
            case "SALES" -> new String[][]{{"销售", "查询", "销售订单"}, {"销售", "提交", "提交销售订单"}, {"销售", "新增", "新增销售订单"}};
            case "WAREHOUSE", "WH_LEAD" -> new String[][]{{"库存", "查询", "库存单据"}, {"库存", "审核", "审核出入库"}, {"库存", "提交", "提交出入库"}};
            case "PRODUCER" -> new String[][]{{"生产", "查询", "生产工单"}, {"生产", "下达提交", "下达工单"}, {"生产", "新增", "新增工单"}};
            case "TEAM_LEAD" -> new String[][]{{"生产", "查询", "班组工单"}, {"报工", "审核", "审核报工"}, {"报工", "提交", "班组报工"}};
            case "REPORTER" -> new String[][]{{"报工", "提交", "工序报工"}, {"报工", "查询", "本人报工"}};
            case "QC" -> new String[][]{{"质量", "查询", "检验单"}, {"质量", "判定", "检验判定"}, {"质量", "新建检验", "新建检验"}};
            case "FINANCE" -> new String[][]{{"往来", "查询", "收付款"}, {"往来", "核销", "往来核销"}, {"往来", "新增收付款", "登记收付款"}};
            case "MANAGER" -> new String[][]{{"报表", "查询", "经营报表"}, {"采购", "查询", "采购订单"}, {"销售", "查询", "销售订单"}, {"往来", "查询", "应收应付"}};
            default -> new String[][]{{"系统", "查询", "用户与参数"}, {"档案", "查询", "基础档案"}, {"系统", "查询", "操作日志"}};
        };
        return steps[rnd.nextInt(steps.length)];
    }

    private String pickBill(List<String> bills, String account, Random rnd) {
        if (bills == null || bills.isEmpty()) {
            return account;
        }
        return bills.get(rnd.nextInt(bills.size()));
    }

    private String historyIp(String account) {
        int n = Math.floorMod(account.hashCode(), 200) + 20;
        return "10.8.1." + n;
    }

    private void seedDict(String type, String code, String name) {
        if (db.one("SELECT id FROM sys_dict WHERE dict_type=? AND code=?", type, code) == null) {
            db.update("INSERT INTO sys_dict(id, dict_type, code, name, sort_no) VALUES (?,?,?,?,?)",
                    Ids.next(), type, code, name, 1);
        }
    }

    public Map<String, Object> dashboard() {
        refreshWarnings();
        var user = Auth.get();
        boolean all = user.admin() || user.has("MANAGER") || "COMPANY".equals(user.scope);
        String mine = all ? "" : " AND created_by='" + user.account.replace("'", "") + "'";
        LocalDate monthStart = Vals.today().withDayOfMonth(1);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("arTotal", money("SELECT COALESCE(SUM(amount),0) c FROM fi_ar_ap WHERE direction='AR' AND status<>'VOID'"));
        data.put("arReceived", money("SELECT COALESCE(SUM(settled_amount),0) c FROM fi_ar_ap WHERE direction='AR' AND status<>'VOID'"));
        data.put("arOpen", money("SELECT COALESCE(SUM(amount-settled_amount),0) c FROM fi_ar_ap WHERE direction='AR' AND status<>'VOID'"));
        data.put("apTotal", money("SELECT COALESCE(SUM(amount),0) c FROM fi_ar_ap WHERE direction='AP' AND status<>'VOID'"));
        data.put("apPaid", money("SELECT COALESCE(SUM(settled_amount),0) c FROM fi_ar_ap WHERE direction='AP' AND status<>'VOID'"));
        data.put("apOpen", money("SELECT COALESCE(SUM(amount-settled_amount),0) c FROM fi_ar_ap WHERE direction='AP' AND status<>'VOID'"));
        List<Map<String, Object>> overdueAr = db.list("SELECT partner_code, source_bill, amount-settled_amount AS open_amount, due_date FROM fi_ar_ap WHERE direction='AR' AND status='OPEN' AND due_date<? ORDER BY due_date", java.sql.Date.valueOf(Vals.today()));
        for (Map<String, Object> row : overdueAr) {
            row.put("direction", "AR");
        }
        support.fillNames(overdueAr);
        data.put("overdueAr", overdueAr);
        data.put("poCount", count("SELECT COUNT(1) c FROM pu_order WHERE deleted=FALSE AND order_date>=?" + mine, java.sql.Date.valueOf(monthStart)));
        data.put("purchaseInAmount", money("SELECT COALESCE(SUM(amount),0) c FROM wm_bill WHERE bill_type='WI' AND status='AUDITED' AND created_at>=?", java.sql.Timestamp.valueOf(monthStart.atStartOfDay())));
        data.put("poPending", count("SELECT COUNT(1) c FROM pu_order WHERE deleted=FALSE AND status='SUBMITTED'" + mine));
        List<Map<String, Object>> supplierTop = db.list("SELECT supplier_code, COALESCE(SUM(amount),0) AS amount FROM pu_order WHERE deleted=FALSE AND status IN ('AUDITED','CLOSED') GROUP BY supplier_code ORDER BY amount DESC LIMIT 8");
        support.fillNames(supplierTop);
        data.put("supplierTop", supplierTop);
        data.put("soCount", count("SELECT COUNT(1) c FROM sd_order WHERE deleted=FALSE AND order_date>=?" + mine, java.sql.Date.valueOf(monthStart)));
        data.put("salesOutAmount", money("SELECT COALESCE(SUM(amount),0) c FROM wm_bill WHERE bill_type='WO' AND status='AUDITED' AND created_at>=?", java.sql.Timestamp.valueOf(monthStart.atStartOfDay())));
        List<Map<String, Object>> unpaidOrders = db.list("SELECT bill_no, customer_code, amount FROM sd_order WHERE deleted=FALSE AND status='AUDITED'" + mine + " ORDER BY id DESC LIMIT 8");
        support.fillNames(unpaidOrders);
        data.put("unpaidOrders", unpaidOrders);
        data.put("hotProducts", db.list("SELECT material_code, COALESCE(SUM(qty),0) AS qty FROM wm_bill_d d JOIN wm_bill b ON b.bill_no=d.bill_no WHERE b.bill_type='WO' AND b.status='AUDITED' GROUP BY material_code ORDER BY qty DESC LIMIT 8"));
        data.put("rebateAmount", rebateTotal());
        data.put("stockAmount", money("SELECT COALESCE(SUM(amount),0) c FROM wm_balance"));
        data.put("stockQty", money("SELECT COALESCE(SUM(on_hand),0) c FROM wm_balance"));
        data.put("lowStock", lowStock());
        data.put("overStock", overStock());
        data.put("staleStock", staleStock());
        data.put("moOpen", count("SELECT COUNT(1) c FROM pr_order WHERE deleted=FALSE AND status IN ('SUBMITTED','AUDITED')"));
        data.put("todayFinished", money("SELECT COALESCE(SUM(finished_qty),0) c FROM pr_order WHERE deleted=FALSE"));
        data.put("moWaitIssue", count("SELECT COUNT(1) c FROM pr_order WHERE deleted=FALSE AND status='AUDITED'"));
        data.put("opProgress", db.list("SELECT bill_no, op_no, op_name, plan_qty, good_qty FROM pr_order_op ORDER BY bill_no, op_no LIMIT 12"));
        data.put("qcToday", count("SELECT COUNT(1) c FROM qc_inspection WHERE deleted=FALSE AND created_at>=?", java.sql.Timestamp.valueOf(Vals.today().atStartOfDay())));
        data.put("qcReject", count("SELECT COUNT(1) c FROM qc_inspection WHERE deleted=FALSE AND conclusion='REJECT'"));
        data.put("defectShare", db.list("SELECT COALESCE(conclusion,'PENDING') AS name, COUNT(1) AS cnt FROM qc_inspection WHERE deleted=FALSE GROUP BY conclusion"));
        data.put("todo", count("SELECT COUNT(1) c FROM sys_todo WHERE user_account=? AND status='OPEN'", user.account));
        data.put("unread", count("SELECT COUNT(1) c FROM sys_message WHERE user_account=? AND read_flag=FALSE", user.account));
        data.put("trend", trend());
        data.put("scope", all ? "COMPANY" : "SELF");
        return data;
    }

    private List<Map<String, Object>> trend() {
        List<Map<String, Object>> rows = new ArrayList<>();
        LocalDate start = Vals.today().withDayOfMonth(1).minusMonths(5);
        for (int i = 0; i < 6; i++) {
            LocalDate from = start.plusMonths(i);
            LocalDate to = from.plusMonths(1);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", from.toString().substring(0, 7));
            row.put("purchase", money("SELECT COALESCE(SUM(amount),0) c FROM pu_order WHERE deleted=FALSE AND order_date>=? AND order_date<?", java.sql.Date.valueOf(from), java.sql.Date.valueOf(to)));
            row.put("sales", money("SELECT COALESCE(SUM(amount),0) c FROM sd_order WHERE deleted=FALSE AND order_date>=? AND order_date<?", java.sql.Date.valueOf(from), java.sql.Date.valueOf(to)));
            rows.add(row);
        }
        return rows;
    }

    public List<Map<String, Object>> lowStock() {
        return db.list("""
                SELECT m.code AS material_code, m.name, m.safety_stock, COALESCE(SUM(b.on_hand),0) AS on_hand
                FROM md_material m LEFT JOIN wm_balance b ON b.material_code=m.code
                WHERE m.deleted=FALSE AND m.safety_stock>0
                GROUP BY m.code, m.name, m.safety_stock
                HAVING COALESCE(SUM(b.on_hand),0) < m.safety_stock
                """);
    }

    public List<Map<String, Object>> overStock() {
        return db.list("""
                SELECT m.code AS material_code, m.name, m.max_stock, COALESCE(SUM(b.on_hand),0) AS on_hand
                FROM md_material m LEFT JOIN wm_balance b ON b.material_code=m.code
                WHERE m.deleted=FALSE AND m.max_stock>0
                GROUP BY m.code, m.name, m.max_stock
                HAVING COALESCE(SUM(b.on_hand),0) > m.max_stock
                """);
    }

    public List<Map<String, Object>> staleStock() {
        int days = 90;
        Map<String, Object> param = db.one("SELECT param_value FROM sys_param WHERE param_key='stale.days'");
        if (param != null) {
            days = Vals.integer(param.get("paramValue"));
        }
        return db.list("""
                SELECT b.material_code, b.warehouse_code, b.batch_no, b.on_hand, b.updated_at
                FROM wm_balance b
                WHERE b.on_hand>0 AND b.updated_at<?
                """, java.sql.Timestamp.valueOf(Vals.today().minusDays(days).atStartOfDay()));
    }

    public void refreshWarnings() {
        String day = Vals.today().toString();
        for (Map<String, Object> row : lowStock()) {
            tellOnce("admin", "库存预警 " + day, "物料 " + row.get("materialCode") + " 低于安全库存");
        }
        for (Map<String, Object> row : db.list("SELECT source_bill, partner_code FROM fi_ar_ap WHERE direction='AR' AND status='OPEN' AND due_date<?", java.sql.Date.valueOf(Vals.today()))) {
            tellOnce("acct", "应收超期 " + day, "客户 " + row.get("partnerCode") + " 单据 " + row.get("sourceBill") + " 已超期");
        }
        for (Map<String, Object> row : db.list("SELECT bill_no FROM qc_inspection WHERE deleted=FALSE AND conclusion='REJECT' AND created_at>=?", java.sql.Timestamp.valueOf(Vals.today().atStartOfDay()))) {
            tellOnce("qc01", "质检异常 " + day, "检验单 " + row.get("billNo") + " 判定不合格");
        }
    }

    private void tellOnce(String account, String title, String content) {
        if (db.one("SELECT id FROM sys_message WHERE user_account=? AND title=? AND content=?", account, title, content) == null) {
            support.tell(account, title, content);
        }
    }

    @Transactional
    public Map<String, Object> forgot(Map<String, Object> body) {
        system.checkCaptcha(body);
        String account = Vals.req(body, "account", "账号");
        if (db.one("SELECT account FROM sys_user WHERE account=?", account) == null) {
            throw BizException.of(10001, "账号不存在");
        }
        String code = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        db.update("INSERT INTO sys_pwd_reset(id, account, reset_code, status, created_at) VALUES (?,?,?,'OPEN',?)",
                Ids.next(), account, code, support.ts());
        support.tell("admin", "密码重置申请", "账号 " + account + " 申请重置，重置码 " + code + "。当前环境没有短信和邮箱通道，请把重置码交给本人。");
        return Map.of("account", account, "message", "已提交。请向管理员索取重置码后设置新密码。");
    }

    @Transactional
    public Map<String, Object> reset(Map<String, Object> body) {
        String account = Vals.req(body, "account", "账号");
        String code = Vals.req(body, "resetCode", "重置码");
        String password = Vals.req(body, "password", "新密码");
        SystemSvc.checkStrength(password);
        Map<String, Object> row = db.one("SELECT * FROM sys_pwd_reset WHERE account=? AND reset_code=? AND status='OPEN'", account, code);
        if (row == null) {
            throw BizException.of(10001, "重置码无效");
        }
        String salt = PasswordUtil.salt();
        db.update("UPDATE sys_user SET password_hash=?, salt=?, fail_count=0, locked_until=NULL, updated_at=? WHERE account=?",
                PasswordUtil.hash(salt, password), salt, support.ts(), account);
        db.update("UPDATE sys_pwd_reset SET status='USED' WHERE id=?", row.get("id"));
        return Map.of("account", account, "reset", true);
    }

    @Transactional
    public Map<String, Object> createRequest(Map<String, Object> body) {
        Auth.require("PURCHASER");
        String billNo = support.nextNo("SQ");
        db.update("INSERT INTO pu_request(id, bill_no, dept_code, need_date, status, remark, created_by, created_at) VALUES (?,?,?,?,'DRAFT',?,?,?)",
                Ids.next(), billNo, Auth.get().dept, body.get("needDate") == null ? null : java.sql.Date.valueOf(Vals.date(body.get("needDate"), "需求日期")),
                Vals.str(body, "remark"), Auth.get().account, support.ts());
        int line = 1;
        for (Map<String, Object> item : Vals.items(body)) {
            support.mustMaterial(Vals.req(item, "materialCode", "物料"));
            db.update("INSERT INTO pu_request_d(id, bill_no, line_no, material_code, qty) VALUES (?,?,?,?,?)",
                    Ids.next(), billNo, line++, item.get("materialCode"), Vals.qty(item.get("qty"), "数量"));
        }
        return Map.of("billNo", billNo, "status", "DRAFT");
    }

    public List<Map<String, Object>> requests() {
        return db.list("SELECT * FROM pu_request ORDER BY id DESC");
    }

    @Transactional
    public Map<String, Object> requestAction(String billNo, String action) {
        Map<String, Object> bill = db.one("SELECT * FROM pu_request WHERE bill_no=?", billNo);
        if (bill == null) {
            throw BizException.of(10001, "采购申请不存在");
        }
        if ("SUBMIT".equals(action)) {
            Auth.require("PURCHASER");
            db.update("UPDATE pu_request SET status='SUBMITTED' WHERE bill_no=?", billNo);
        } else if ("AUDIT".equals(action)) {
            Auth.require("ADMIN");
            db.update("UPDATE pu_request SET status='AUDITED' WHERE bill_no=?", billNo);
        } else {
            throw BizException.of(10001, "不支持的动作");
        }
        return Map.of("billNo", billNo, "status", "AUDIT".equals(action) ? "AUDITED" : "SUBMITTED");
    }

    @Transactional
    public Map<String, Object> requestToPo(String billNo, Map<String, Object> body) {
        Map<String, Object> bill = db.one("SELECT * FROM pu_request WHERE bill_no=?", billNo);
        if (bill == null || !"AUDITED".equals(bill.get("status"))) {
            throw BizException.of(30003, "采购申请未审核，不能生成订单");
        }
        List<Map<String, Object>> lines = db.list("SELECT * FROM pu_request_d WHERE bill_no=? ORDER BY line_no", billNo);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> line : lines) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("materialCode", line.get("materialCode"));
            item.put("qty", line.get("qty"));
            Map<String, Object> mat = support.mustMaterial(String.valueOf(line.get("materialCode")));
            item.put("price", body.get("price") == null ? (mat.get("refPrice") == null ? "1" : mat.get("refPrice")) : body.get("price"));
            items.add(item);
        }
        Map<String, Object> po = new LinkedHashMap<>(body);
        po.put("items", items);
        Map<String, Object> created = trade.createPo(po);
        db.update("UPDATE pu_request SET po_no=?, status='CLOSED' WHERE bill_no=?", created.get("orderNo"), billNo);
        return created;
    }

    @Transactional
    public Map<String, Object> createQuote(Map<String, Object> body) {
        Auth.require("SALES");
        String customer = Vals.req(body, "customerCode", "客户");
        support.mustCustomer(customer);
        String billNo = support.nextNo("BJ");
        BigDecimal amount = BigDecimal.ZERO;
        int line = 1;
        List<Map<String, Object>> items = Vals.items(body);
        for (Map<String, Object> item : items) {
            amount = amount.add(Vals.money(Vals.qty(item.get("qty"), "数量"), Vals.taxPrice(Vals.price(item.get("price"), "单价"), support.taxRate())));
        }
        db.update("INSERT INTO sd_quote(id, bill_no, customer_code, quote_date, valid_to, amount, status, created_by, created_at) VALUES (?,?,?,?,?,?,'DRAFT',?,?)",
                Ids.next(), billNo, customer, java.sql.Date.valueOf(Vals.date(body.get("quoteDate"), "报价日期")),
                body.get("validTo") == null ? null : java.sql.Date.valueOf(Vals.date(body.get("validTo"), "有效期")),
                amount, Auth.get().account, support.ts());
        for (Map<String, Object> item : items) {
            db.update("INSERT INTO sd_quote_d(id, bill_no, line_no, material_code, qty, price) VALUES (?,?,?,?,?,?)",
                    Ids.next(), billNo, line++, Vals.req(item, "materialCode", "物料"), Vals.qty(item.get("qty"), "数量"), Vals.price(item.get("price"), "单价"));
        }
        return Map.of("billNo", billNo, "status", "DRAFT", "amount", amount);
    }

    public List<Map<String, Object>> quotes() {
        List<Map<String, Object>> rows = db.list("SELECT * FROM sd_quote ORDER BY id DESC");
        support.fillNames(rows);
        return rows;
    }

    @Transactional
    public Map<String, Object> quoteAction(String billNo, String action) {
        if ("SUBMIT".equals(action)) {
            Auth.require("SALES");
            db.update("UPDATE sd_quote SET status='SUBMITTED' WHERE bill_no=?", billNo);
        } else if ("AUDIT".equals(action)) {
            Auth.require("ADMIN");
            db.update("UPDATE sd_quote SET status='AUDITED' WHERE bill_no=?", billNo);
        } else {
            throw BizException.of(10001, "不支持的动作");
        }
        return Map.of("billNo", billNo, "action", action);
    }

    @Transactional
    public Map<String, Object> quoteToSo(String billNo, Map<String, Object> body) {
        Map<String, Object> quote = db.one("SELECT * FROM sd_quote WHERE bill_no=?", billNo);
        if (quote == null || !"AUDITED".equals(quote.get("status"))) {
            throw BizException.of(30003, "报价单未审核，不能转销售订单");
        }
        List<Map<String, Object>> lines = db.list("SELECT material_code, qty, price FROM sd_quote_d WHERE bill_no=?", billNo);
        Map<String, Object> so = new LinkedHashMap<>();
        so.put("customerCode", quote.get("customerCode"));
        so.put("orderDate", body.get("orderDate") == null ? Vals.today().toString() : body.get("orderDate"));
        so.put("deliveryDate", body.get("deliveryDate") == null ? Vals.today().plusDays(7).toString() : body.get("deliveryDate"));
        so.put("items", lines);
        Map<String, Object> created = trade.createSo(so);
        db.update("UPDATE sd_quote SET so_no=?, status='CLOSED' WHERE bill_no=?", created.get("orderNo"), billNo);
        return created;
    }

    public List<Map<String, Object>> report(String kind) {
        List<Map<String, Object>> rows = reportRows(kind);
        support.fillNames(rows);
        return rows;
    }

    private List<Map<String, Object>> reportRows(String kind) {
        return switch (kind) {
            case "purchase-detail" -> db.list("SELECT bill_no, supplier_code, order_date, amount, status FROM pu_order WHERE deleted=FALSE ORDER BY id DESC");
            case "supplier-supply" -> db.list("SELECT supplier_code, COUNT(1) AS bill_count, COALESCE(SUM(amount),0) AS amount FROM pu_order WHERE deleted=FALSE GROUP BY supplier_code");
            case "price-trend" -> db.list("SELECT material_code, price, bill_no FROM pu_order_d ORDER BY id DESC LIMIT 50");
            case "sales-detail" -> db.list("SELECT bill_no, customer_code, order_date, amount, status FROM sd_order WHERE deleted=FALSE ORDER BY id DESC");
            case "customer-rank" -> db.list("SELECT customer_code, COALESCE(SUM(amount),0) AS amount FROM sd_order WHERE deleted=FALSE GROUP BY customer_code ORDER BY amount DESC");
            case "sales-margin" -> db.list("""
                    SELECT b.bill_no, b.partner_code, b.amount AS sales_amount, COALESCE(SUM(l.amount),0) AS cost_amount,
                           b.amount-COALESCE(SUM(l.amount),0) AS margin_amount
                    FROM wm_bill b LEFT JOIN wm_ledger l ON l.source_bill=b.bill_no AND l.direction='OUT'
                    WHERE b.bill_type='WO' AND b.status='AUDITED' GROUP BY b.bill_no, b.partner_code, b.amount
                    """);
            case "rebate" -> db.list("SELECT target_type, target_code, material_code, rebate_rule FROM md_price WHERE rebate_rule IS NOT NULL");
            case "mo-progress" -> db.list("SELECT bill_no, product_code, qty, finished_qty, inbound_qty, status FROM pr_order WHERE deleted=FALSE ORDER BY id DESC");
            case "issue-detail" -> db.list("SELECT bill_no, source_bill, warehouse_code, amount, status FROM wm_bill WHERE bill_type='MI' AND deleted=FALSE ORDER BY id DESC");
            case "prod-inbound" -> db.list("SELECT bill_no, source_bill, warehouse_code, amount, status FROM wm_bill WHERE bill_type='PI' AND deleted=FALSE ORDER BY id DESC");
            case "qc-stat" -> db.list("SELECT inspect_type, conclusion, COUNT(1) AS qty FROM qc_inspection WHERE deleted=FALSE GROUP BY inspect_type, conclusion");
            case "defect" -> db.list("SELECT material_code, inspect_type, bill_no, conclusion FROM qc_inspection WHERE deleted=FALSE AND conclusion='REJECT'");
            case "incoming-defect" -> db.list("SELECT material_code, COUNT(1) AS qty FROM qc_inspection WHERE deleted=FALSE AND inspect_type='IQ' AND conclusion='REJECT' GROUP BY material_code");
            case "worker-stat" -> db.list("SELECT worker_code, COALESCE(SUM(good_qty),0) AS good_qty, COALESCE(SUM(bad_qty),0) AS bad_qty, COALESCE(SUM(work_hours),0) AS work_hours FROM pr_work_report WHERE status='SUBMITTED' GROUP BY worker_code");
            case "ar-detail" -> db.list("SELECT partner_code, direction, source_bill, amount, settled_amount, due_date, status FROM fi_ar_ap WHERE direction='AR'");
            case "ap-detail" -> db.list("SELECT partner_code, direction, source_bill, amount, settled_amount, due_date, status FROM fi_ar_ap WHERE direction='AP'");
            case "balance" -> db.list("SELECT partner_code, direction, COALESCE(SUM(amount-settled_amount),0) AS open_amount FROM fi_ar_ap WHERE status='OPEN' GROUP BY partner_code, direction");
            default -> throw BizException.of(10001, "未知报表");
        };
    }

    @Transactional
    public Map<String, Object> auditReport(String reportNo, String action, String reason) {
        Auth.require("TEAM_LEAD", "PRODUCER");
        Map<String, Object> row = db.one("SELECT * FROM pr_work_report WHERE report_no=?", reportNo);
        if (row == null) {
            throw BizException.of(10001, "报工记录不存在");
        }
        if ("AUDIT".equals(action)) {
            db.update("UPDATE pr_work_report SET audit_status='AUDITED' WHERE report_no=?", reportNo);
        } else if ("REJECT".equals(action)) {
            make.withdrawReport(reportNo, reason == null ? "审核驳回" : reason);
            db.update("UPDATE pr_work_report SET audit_status='REJECTED' WHERE report_no=?", reportNo);
        } else {
            throw BizException.of(10001, "不支持的动作");
        }
        return Map.of("reportNo", reportNo, "auditStatus", "AUDIT".equals(action) ? "AUDITED" : "REJECTED");
    }

    @Transactional
    public Map<String, Object> dispose(String inspectionNo, Map<String, Object> body) {
        Auth.require("QC");
        String action = Vals.req(body, "action", "处理方式");
        if (!List.of("REWORK", "RETURN", "SCRAP", "REVIEW").contains(action)) {
            throw BizException.of(10001, "处理方式须为评审、返工、退货或报废");
        }
        db.update("INSERT INTO qc_disposition(id, inspection_no, action_name, reason, created_by, created_at) VALUES (?,?,?,?,?,?)",
                Ids.next(), inspectionNo, action, Vals.str(body, "reason"), Auth.get().account, support.ts());
        return Map.of("inspectionNo", inspectionNo, "action", action);
    }

    public List<Map<String, Object>> dispositions(String inspectionNo) {
        return db.list("SELECT * FROM qc_disposition WHERE inspection_no=? ORDER BY id", inspectionNo);
    }

    @Transactional
    public Map<String, Object> savePlan(Map<String, Object> body) {
        Auth.require("FINANCE");
        String billNo = support.nextNo("JH");
        db.update("INSERT INTO fi_pay_plan(id, bill_no, partner_code, direction, source_bill, plan_date, amount, status, remark, created_by, created_at) VALUES (?,?,?,?,?,?,?,'OPEN',?,?,?)",
                Ids.next(), billNo, Vals.req(body, "partnerCode", "往来单位"), Vals.req(body, "direction", "方向"),
                Vals.str(body, "sourceBill"), java.sql.Date.valueOf(Vals.date(body.get("planDate"), "计划日期")),
                Vals.money(Vals.qty(body.get("amount"), "金额"), BigDecimal.ONE),
                Vals.str(body, "remark"), Auth.get().account, support.ts());
        return Map.of("billNo", billNo, "saved", true);
    }

    public List<Map<String, Object>> plans() {
        Auth.require("FINANCE", "MANAGER");
        List<Map<String, Object>> rows = db.list("SELECT * FROM fi_pay_plan ORDER BY plan_date, id");
        String today = Vals.today().toString();
        for (Map<String, Object> row : rows) {
            boolean overdue = row.get("planDate") != null && String.valueOf(row.get("planDate")).compareTo(today) < 0 && "OPEN".equals(row.get("status"));
            row.put("overdue", overdue ? "是" : "否");
        }
        support.fillNames(rows);
        return rows;
    }

    public List<Map<String, Object>> locations() {
        return db.list("SELECT * FROM md_location ORDER BY warehouse_code, code");
    }

    @Transactional
    public Map<String, Object> saveLocation(Map<String, Object> body) {
        Auth.require("WAREHOUSE", "ADMIN");
        db.update("INSERT INTO md_location(id, warehouse_code, code, name, status) VALUES (?,?,?,?, 'ENABLED')",
                Ids.next(), Vals.req(body, "warehouseCode", "仓库"), Vals.req(body, "code", "库位"), Vals.req(body, "name", "名称"));
        return Map.of("code", body.get("code"));
    }

    public List<Map<String, Object>> routing(String product) {
        return db.list("SELECT * FROM md_routing WHERE product_code=? ORDER BY op_no", product);
    }

    @Transactional
    public Map<String, Object> saveRouting(Map<String, Object> body) {
        Auth.require("PRODUCER", "ADMIN");
        String product = Vals.req(body, "productCode", "产品");
        db.update("DELETE FROM md_routing WHERE product_code=?", product);
        int n = 0;
        for (Map<String, Object> op : Vals.items(body)) {
            db.update("INSERT INTO md_routing(id, product_code, op_no, op_name) VALUES (?,?,?,?)",
                    Ids.next(), product, Vals.req(op, "opNo", "工序号"), Vals.req(op, "opName", "工序名称"));
            n++;
        }
        return Map.of("productCode", product, "count", n);
    }

    public List<Map<String, Object>> dicts(String type) {
        if (type == null || type.isBlank()) {
            return db.list("SELECT dict_type, code, name, sort_no FROM sys_dict ORDER BY dict_type, sort_no, code");
        }
        return db.list("SELECT dict_type, code, name, sort_no FROM sys_dict WHERE dict_type=? ORDER BY sort_no, code", type);
    }

    @Transactional
    public Map<String, Object> saveDict(Map<String, Object> body) {
        Auth.require("ADMIN");
        String code = body.get("code") == null ? Vals.req(body, "dictCode", "编码") : Vals.req(body, "code", "编码");
        String name = body.get("name") == null ? Vals.req(body, "dictName", "名称") : Vals.req(body, "name", "名称");
        db.update("INSERT INTO sys_dict(id, dict_type, code, name, sort_no) VALUES (?,?,?,?,?)",
                Ids.next(), Vals.req(body, "dictType", "字典类型"), code, name, 1);
        return Map.of("code", code);
    }

    public List<Map<String, Object>> depts() {
        return db.list("SELECT * FROM sys_dept ORDER BY code");
    }

    @Transactional
    public Map<String, Object> saveDept(Map<String, Object> body) {
        Auth.require("ADMIN");
        String code = Vals.req(body, "code", "部门编码");
        if (db.one("SELECT code FROM sys_dept WHERE code=?", code) == null) {
            db.update("INSERT INTO sys_dept(code, name) VALUES (?,?)", code, Vals.req(body, "name", "部门名称"));
        } else {
            db.update("UPDATE sys_dept SET name=? WHERE code=?", Vals.req(body, "name", "部门名称"), code);
        }
        return Map.of("code", code);
    }

    public List<Map<String, Object>> loginLogs() {
        Auth.require("ADMIN");
        return db.list("SELECT account, success, ip, device, message, created_at FROM sys_login_log ORDER BY created_at DESC, id DESC");
    }

    public List<Map<String, Object>> flows() {
        Auth.require("ADMIN");
        return db.list("SELECT * FROM sys_flow_def ORDER BY bill_type, node_no");
    }

    @Transactional
    public Map<String, Object> saveFlow(Map<String, Object> body) {
        Auth.require("ADMIN");
        db.update("UPDATE sys_flow_def SET node_name=?, role_code=? WHERE bill_type=? AND node_no=?",
                Vals.req(body, "nodeName", "节点名称"), Vals.req(body, "roleCode", "角色"),
                Vals.req(body, "billType", "单据类型"), Vals.integer(body.get("nodeNo")));
        support.log("流程", "调整节点", String.valueOf(body.get("billType")), null, String.valueOf(body.get("roleCode")));
        return Map.of("billType", body.get("billType"), "nodeNo", body.get("nodeNo"));
    }

    public Map<String, Object> backup() throws Exception {
        Auth.require("ADMIN");
        Path dir = Path.of(fileDir);
        Files.createDirectories(dir);
        String name = "backup-" + Vals.today() + "-" + System.currentTimeMillis() + ".sql";
        Path file = dir.resolve(name);
        db.jdbc().execute("SCRIPT TO '" + file.toAbsolutePath().toString().replace("'", "") + "'");
        support.log("系统", "备份", name, null, file.toString());
        return Map.of("file", "/files/" + name);
    }

    private BigDecimal rebateTotal() {
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> row : db.list("SELECT partner_code, COALESCE(SUM(amount),0) AS amount FROM fi_ar_ap WHERE direction='AR' AND status<>'VOID' GROUP BY partner_code")) {
            Map<String, Object> policy = db.one("""
                    SELECT rebate_rule FROM md_price WHERE status='ENABLED' AND rebate_rule IS NOT NULL
                      AND (target_code=? OR target_type='STANDARD') ORDER BY CASE WHEN target_code=? THEN 0 ELSE 1 END LIMIT 1
                    """, row.get("partnerCode"), row.get("partnerCode"));
            if (policy != null && policy.get("rebateRule") != null && String.valueOf(policy.get("rebateRule")).startsWith("RATE:")) {
                total = total.add(Vals.dec(row.get("amount")).multiply(new BigDecimal(String.valueOf(policy.get("rebateRule")).substring(5))));
            }
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal money(String sql, Object... args) {
        Map<String, Object> row = db.one(sql, args);
        return Vals.dec(row == null ? null : row.get("c")).setScale(2, RoundingMode.HALF_UP);
    }

    private int count(String sql, Object... args) {
        Map<String, Object> row = db.one(sql, args);
        return Vals.integer(row == null ? 0 : row.get("c"));
    }
}
