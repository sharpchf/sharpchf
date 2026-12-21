package com.sharpchf.idc.seed;

import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import com.sharpchf.idc.security.PasswordUtil;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Timestamp;

@Component
public class Seeder implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public Seeder(Db db) {
        this.jdbc = db.jdbc();
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer n = jdbc.queryForObject("SELECT COUNT(1) FROM sys_user", Integer.class);
        if (n != null && n > 0) {
            return;
        }
        Timestamp now = Timestamp.valueOf(Vals.now());
        dept("PUR", "采购部");
        dept("SAL", "销售部");
        dept("WH", "仓储部");
        dept("PRD", "生产部");
        dept("QC", "质量部");
        dept("FIN", "财务部");
        dept("ADM", "管理部");
        role("ADMIN", "系统管理员");
        role("PURCHASER", "采购业务员");
        role("SALES", "销售业务员");
        role("WAREHOUSE", "仓库管理员");
        role("WH_LEAD", "仓管主管");
        role("PRODUCER", "生产管理员");
        role("QC", "质检员");
        role("REPORTER", "车间操作工");
        role("TEAM_LEAD", "班组长");
        role("FINANCE", "往来会计");
        role("MANAGER", "管理层");
        user("admin", "系统管理员", "ADM", null, "COMPANY", "ADMIN");
        user("buyer", "周采购", "PUR", null, "DEPT", "PURCHASER");
        user("seller", "李销售", "SAL", null, "DEPT", "SALES");
        user("keeper", "王仓管", "WH", null, "COMPANY", "WAREHOUSE");
        user("whlead", "赵主管", "WH", null, "COMPANY", "WH_LEAD");
        user("planner", "陈生产", "PRD", null, "COMPANY", "PRODUCER");
        user("qc01", "孙质检", "QC", null, "COMPANY", "QC");
        user("worker", "吴操作", "PRD", "A", "SELF", "REPORTER");
        user("leader", "郑班长", "PRD", "A", "DEPT", "TEAM_LEAD");
        user("acct", "钱会计", "FIN", null, "COMPANY", "FINANCE");
        user("boss", "冯经理", "ADM", null, "COMPANY", "MANAGER");
        menu("home", "信息中心", "/home", 1);
        menu("pu", "采购管理", "/pu", 2);
        menu("sd", "销售管理", "/sd", 3);
        menu("wm", "库存管理", "/wm", 4);
        menu("pr", "生产管理", "/pr", 5);
        menu("qc", "质量管理", "/qc", 6);
        menu("bc", "报工管理", "/bc", 7);
        menu("fi", "往来管理", "/fi", 8);
        menu("sys", "系统管理", "/sys", 9);
        grant("ADMIN", "home", "pu", "sd", "wm", "pr", "qc", "bc", "fi", "sys");
        grant("PURCHASER", "home", "pu");
        grant("SALES", "home", "sd");
        grant("WAREHOUSE", "home", "wm");
        grant("WH_LEAD", "home", "wm");
        grant("PRODUCER", "home", "pr", "bc");
        grant("QC", "home", "qc");
        grant("REPORTER", "home", "bc");
        grant("TEAM_LEAD", "home", "bc");
        grant("FINANCE", "home", "fi");
        grant("MANAGER", "home", "pu", "sd", "wm", "pr", "qc", "bc", "fi");
        dict("unit", "PCS", "件", 1);
        dict("unit", "KG", "千克", 2);
        dict("settle", "MONTH", "月结", 1);
        dict("settle", "CASH", "现结", 2);
        dict("category", "RAW", "原材料", 1);
        dict("category", "FG", "产成品", 2);
        dict("bill_type", "PO", "采购订单", 1);
        dict("bill_type", "SO", "销售订单", 2);
        dict("bill_type", "WI", "采购入库", 3);
        dict("bill_type", "WO", "销售出库", 4);
        dict("bill_type", "MI", "生产发料", 5);
        dict("bill_type", "PI", "生产入库", 6);
        dict("bill_type", "RI", "退货入库", 7);
        dict("bill_type", "TF", "调拨", 8);
        dict("bill_type", "PD", "盘点", 9);
        param("tax_rate", "0.13", "默认税率，单价为未税单价");
        param("lock_days", "7", "库存锁定天数");
        param("over_receive_rate", "0", "默认允许超收比例");
        param("over_report_rate", "0", "默认允许超报比例");
        param("org_code", "HQ", "默认组织");
        param("org_name", "本公司", "组织名称");
        flow("PO", 1, "审核", "ADMIN");
        flow("SO", 1, "审核", "ADMIN");
        flow("MO", 1, "审核", "ADMIN");
        for (String type : new String[]{"WI", "WO", "MI", "PI", "RI", "TF", "PD"}) {
            flow(type, 1, "审核", "WH_LEAD");
        }
        flow("SK", 1, "一级审核", "FINANCE");
        flow("SK", 2, "二级审核", "ADMIN");
        flow("FK", 1, "一级审核", "FINANCE");
        flow("FK", 2, "二级审核", "ADMIN");
        flow("QC", 1, "判定", "QC");
        material("WL0001", "冷轧钢板", "1.2*1250", "KG", "RAW", true, false, true, "RM01", "0");
        material("WL0002", "焊接螺母", "M8", "PCS", "RAW", true, false, false, "RM01", "0");
        material("WL0003", "支架总成", "ZA-100", "PCS", "FG", true, true, true, "CP01", "0");
        supplier("GYS0001", "华东钢材", "钢材、标准件", "MONTH", 30, "陈工", "13800000001");
        customer("KH0001", "北城装备", new BigDecimal("100000.00"), 30, "MONTH", "STANDARD", "刘工", "13900000001");
        warehouse("RM01", "原料仓", "RAW", "王仓管");
        warehouse("CP01", "成品仓", "FG", "王仓管");
        long bomId = Ids.next();
        jdbc.update("INSERT INTO md_bom(id, parent_code, import_batch, status, created_by, created_at) VALUES (?,?,?,'ENABLED','admin',?)",
                bomId, "WL0003", "IMP0001", now);
        jdbc.update("INSERT INTO md_bom_item(id, bom_id, child_code, std_qty, loss_rate, effective_date) VALUES (?,?,?,2,0.0500,?)",
                Ids.next(), bomId, "WL0001", java.sql.Date.valueOf(Vals.today()));
        jdbc.update("INSERT INTO md_bom_item(id, bom_id, child_code, std_qty, loss_rate, effective_date) VALUES (?,?,?,1,0,?)",
                Ids.next(), bomId, "WL0002", java.sql.Date.valueOf(Vals.today()));
        price("SUPPLIER", "GYS0001", "WL0001", "10", null, null);
        price("SUPPLIER", "GYS0001", "WL0002", "6", null, null);
        price("STANDARD", "*", "WL0003", "100", "80", "RATE:0.02");
        price("CUSTOMER", "KH0001", "WL0003", "100", "90", "RATE:0.02");
        standard(null, "RAW", "外观", "全检", "无锈蚀、无变形");
        standard(null, "RAW", "尺寸", "AQL1.0", "符合图纸公差");
        standard(null, "FG", "外观", "全检", "无划伤、标识清晰");
        standard(null, "FG", "装配", "全检", "螺母扭矩合格");
        opening(1, "WL0001", "RM01", "RM-A", "1000", "10000", "10");
        opening(2, "WL0002", "RM01", "RM-B", "800", "4800", "6");
        opening(3, "WL0003", "CP01", "FG-A", "20", "2000", "100");
        for (int i = 1; i <= 20; i++) {
            jdbc.update("INSERT INTO wm_serial(serial_no, material_code, batch_no, location, status, updated_at) VALUES (?,?,?,?, 'IN_STOCK', ?)",
                    String.format("SN%04d", i), "WL0003", "FG-A", "CP01", now);
        }
    }

    private void dept(String code, String name) {
        jdbc.update("INSERT INTO sys_dept(code, name) VALUES (?,?)", code, name);
    }

    private void role(String code, String name) {
        jdbc.update("INSERT INTO sys_role(code, name) VALUES (?,?)", code, name);
    }

    private void user(String account, String name, String dept, String team, String scope, String role) {
        String salt = PasswordUtil.salt();
        long id = Ids.next();
        Timestamp now = Timestamp.valueOf(Vals.now());
        jdbc.update("""
                INSERT INTO sys_user(id, account, password_hash, salt, user_name, dept_code, team_code, data_scope, status, fail_count, created_at, updated_at)
                VALUES (?,?,?,?,?,?,?,?,'ENABLED',0,?,?)
                """, id, account, PasswordUtil.hash(salt, "Init@2026"), salt, name, dept, team, scope, now, now);
        jdbc.update("INSERT INTO sys_user_role(user_id, role_code) VALUES (?,?)", id, role);
    }

    private void menu(String code, String name, String path, int sort) {
        jdbc.update("INSERT INTO sys_menu(code, name, path, sort_no) VALUES (?,?,?,?)", code, name, path, sort);
    }

    private void grant(String role, String... menus) {
        for (String menu : menus) {
            jdbc.update("INSERT INTO sys_role_menu(role_code, menu_code) VALUES (?,?)", role, menu);
        }
    }

    private void dict(String type, String code, String name, int sort) {
        jdbc.update("INSERT INTO sys_dict(id, dict_type, code, name, sort_no) VALUES (?,?,?,?,?)", Ids.next(), type, code, name, sort);
    }

    private void param(String key, String value, String remark) {
        jdbc.update("INSERT INTO sys_param(param_key, param_value, remark) VALUES (?,?,?)", key, value, remark);
    }

    private void flow(String type, int node, String name, String role) {
        jdbc.update("INSERT INTO sys_flow_def(id, bill_type, node_no, node_name, role_code) VALUES (?,?,?,?,?)", Ids.next(), type, node, name, role);
    }

    private void material(String code, String name, String spec, String unit, String category, boolean batch, boolean serial, boolean inspect, String wh, String over) {
        Timestamp now = Timestamp.valueOf(Vals.now());
        jdbc.update("""
                INSERT INTO md_material(id, code, name, spec, unit_code, category, batch_flag, serial_flag, inspect_flag, default_wh, over_receive_rate, status, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,'ENABLED','admin',?,1,FALSE)
                """, Ids.next(), code, name, spec, unit, category, batch, serial, inspect, wh, new BigDecimal(over), now);
    }

    private void supplier(String code, String name, String scope, String settle, int days, String contact, String phone) {
        Timestamp now = Timestamp.valueOf(Vals.now());
        jdbc.update("""
                INSERT INTO md_supplier(id, code, name, supply_scope, settle_method, account_days, contact_name, phone, status, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,?,?,?,'ENABLED','admin',?,1,FALSE)
                """, Ids.next(), code, name, scope, settle, days, contact, phone, now);
    }

    private void customer(String code, String name, BigDecimal credit, int days, String settle, String policy, String contact, String phone) {
        Timestamp now = Timestamp.valueOf(Vals.now());
        jdbc.update("""
                INSERT INTO md_customer(id, code, name, credit_limit, account_days, settle_method, price_policy, contact_name, phone, status, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,?,?,?,?,'ENABLED','admin',?,1,FALSE)
                """, Ids.next(), code, name, credit, days, settle, policy, contact, phone, now);
    }

    private void warehouse(String code, String name, String type, String manager) {
        Timestamp now = Timestamp.valueOf(Vals.now());
        jdbc.update("""
                INSERT INTO md_warehouse(id, code, name, wh_type, manager_name, status, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,'ENABLED','admin',?,1,FALSE)
                """, Ids.next(), code, name, type, manager, now);
    }

    private void price(String type, String target, String material, String agree, String floor, String rebate) {
        jdbc.update("""
                INSERT INTO md_price(id, target_type, target_code, material_code, agree_price, floor_price, rebate_rule, status)
                VALUES (?,?,?,?,?,?,?,'ENABLED')
                """, Ids.next(), type, target, material,
                agree == null ? null : new BigDecimal(agree),
                floor == null ? null : new BigDecimal(floor), rebate);
    }

    private void standard(String material, String category, String item, String sample, String judge) {
        jdbc.update("""
                INSERT INTO qc_standard(id, material_code, category, item_name, sample_rule, judge_std, status)
                VALUES (?,?,?,?,?,?,'ENABLED')
                """, Ids.next(), material, category, item, sample, judge);
    }

    private void opening(int line, String material, String wh, String batch, String qty, String amount, String price) {
        Timestamp at = Timestamp.valueOf(Vals.today().minusDays(20).atStartOfDay());
        jdbc.update("""
                INSERT INTO wm_balance(id, material_code, warehouse_code, batch_no, on_hand, locked_qty, amount, version, updated_at)
                VALUES (?,?,?,?,?,0,?,0,?)
                """, Ids.next(), material, wh, batch, new BigDecimal(qty), new BigDecimal(amount), at);
        jdbc.update("""
                INSERT INTO wm_ledger(id, material_code, warehouse_code, batch_no, bill_type, direction, qty, price, amount, balance_qty, balance_amount, source_bill, source_line, posting_no, occurred_at)
                VALUES (?,?,?,?,'OPEN','IN',?,?,?,?,?,'OPEN',?,0,?)
                """, Ids.next(), material, wh, batch, new BigDecimal(qty), new BigDecimal(price), new BigDecimal(amount), new BigDecimal(qty), new BigDecimal(amount), line, at);
        jdbc.update("INSERT INTO wm_batch_status(material_code, batch_no, status) VALUES (?,?,'AVAILABLE')", material, batch);
        jdbc.update("""
                INSERT INTO wm_batch_flow(id, batch_no, direction, source_bill, source_type, qty, occurred_at, breakpoint_flag, remark)
                VALUES (?,?,'IN','OPEN','OPEN',?,?,FALSE,'期初入库')
                """, Ids.next(), batch, new BigDecimal(qty), at);
    }
}
