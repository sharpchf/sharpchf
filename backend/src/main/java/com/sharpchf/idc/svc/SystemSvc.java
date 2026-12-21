package com.sharpchf.idc.svc;

import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.CurrentUser;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Rows;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import com.sharpchf.idc.security.JwtService;
import com.sharpchf.idc.security.PasswordUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SystemSvc {
    private final Db db;
    private final SupportSvc support;
    private final JwtService jwt;

    public SystemSvc(Db db, SupportSvc support, JwtService jwt) {
        this.db = db;
        this.support = support;
        this.jwt = jwt;
    }

    @Transactional
    public Map<String, Object> captcha() {
        String id = java.util.UUID.randomUUID().toString().replace("-", "");
        String code = String.valueOf(1000 + new java.util.Random().nextInt(9000));
        db.update("INSERT INTO sys_captcha(id, code, expire_at) VALUES (?,?,?)", id, code, support.ts(Vals.now().plusMinutes(5)));
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' width='96' height='32'><rect width='96' height='32' fill='#eef3f7'/><text x='18' y='22' font-size='18' fill='#14324f'>" + code + "</text></svg>";
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("captchaId", id);
        data.put("image", "data:image/svg+xml;base64," + java.util.Base64.getEncoder().encodeToString(svg.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return data;
    }

    public void checkCaptcha(Map<String, Object> body) {
        if (!Boolean.TRUE.equals(body.get("requireCaptcha")) && !"true".equals(String.valueOf(body.get("requireCaptcha")))) {
            return;
        }
        String id = Vals.req(body, "captchaId", "验证码");
        String code = Vals.req(body, "captcha", "验证码");
        Map<String, Object> row = db.one("SELECT * FROM sys_captcha WHERE id=?", id);
        db.update("DELETE FROM sys_captcha WHERE id=?", id);
        if (row == null || !code.equalsIgnoreCase(String.valueOf(row.get("code")))
                || String.valueOf(row.get("expireAt")).compareTo(Vals.now().format(Vals.DT)) < 0) {
            throw BizException.of(10001, "验证码错误或已过期");
        }
    }

    public static void checkStrength(String password) {
        if (password == null || password.length() < 8 || !password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw BizException.of(10001, "密码至少 8 位，且同时包含字母和数字");
        }
    }

    @Transactional
    public Map<String, Object> login(Map<String, Object> body, String client, String device) {
        checkCaptcha(body);
        String account = Vals.str(body, "account");
        String password = Vals.str(body, "password");
        if (account == null || account.length() < 4 || account.length() > 32) {
            throw BizException.of(10001, "登录账号长度须为 4 至 32");
        }
        if (password == null || password.length() < 6 || password.length() > 64) {
            throw BizException.of(10001, "密码长度须为 6 至 64");
        }
        Map<String, Object> user = db.one("SELECT * FROM sys_user WHERE account=?", account);
        if (user == null || "DISABLED".equals(user.get("status"))) {
            db.update("INSERT INTO sys_login_log(id, account, success, ip, message, device, created_at) VALUES (?,?,FALSE,?,?,?,?)",
                    Ids.next(), account, Vals.ip(), "账号或密码错误", device, support.ts());
            throw BizException.of(20001, "账号或密码错误");
        }
        if (user.get("lockedUntil") != null && String.valueOf(user.get("lockedUntil")).compareTo(Vals.now().format(Vals.DT)) > 0) {
            throw BizException.of(20004, "账号已锁定，请 30 分钟后再试或联系管理员解锁");
        }
        if (!PasswordUtil.matches(String.valueOf(user.get("salt")), password, String.valueOf(user.get("passwordHash")))) {
            int fails = Vals.integer(user.get("failCount")) + 1;
            LocalDateTime until = fails >= 5 ? Vals.now().plusMinutes(30) : null;
            db.update("UPDATE sys_user SET fail_count=?, locked_until=? WHERE id=?", fails, until == null ? null : support.ts(until), Long.valueOf(String.valueOf(user.get("id"))));
            db.update("INSERT INTO sys_login_log(id, account, success, ip, message, device, created_at) VALUES (?,?,FALSE,?,?,?,?)",
                    Ids.next(), account, Vals.ip(), "密码错误", device, support.ts());
            if (fails >= 5) {
                throw BizException.of(20004, "连续登录失败 5 次，账号已锁定 30 分钟");
            }
            throw BizException.of(20001, "账号或密码错误");
        }
        db.update("UPDATE sys_user SET fail_count=0, locked_until=NULL WHERE id=?", Long.valueOf(String.valueOf(user.get("id"))));
        db.update("INSERT INTO sys_login_log(id, account, success, ip, message, device, created_at) VALUES (?,?,TRUE,?,?,?,?)",
                Ids.next(), account, Vals.ip(), client, device, support.ts());
        List<Map<String, Object>> roles = db.list("SELECT role_code FROM sys_user_role WHERE user_id=?", Long.valueOf(String.valueOf(user.get("id"))));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwt.issue(account));
        data.put("expiresIn", jwt.expiresIn());
        data.put("userName", user.get("userName"));
        data.put("account", account);
        data.put("deptCode", user.get("deptCode"));
        data.put("dataScope", user.get("dataScope"));
        data.put("roles", roles.stream().map(r -> r.get("roleCode")).toList());
        return data;
    }

    @Transactional
    public Map<String, Object> changePassword(Map<String, Object> body) {
        String oldPassword = Vals.req(body, "oldPassword", "原密码");
        String newPassword = Vals.req(body, "newPassword", "新密码");
        checkStrength(newPassword);
        if (oldPassword.equals(newPassword)) {
            throw BizException.of(10001, "新密码不能与原密码相同");
        }
        String account = Auth.get().account;
        Map<String, Object> user = db.one("SELECT * FROM sys_user WHERE account=?", account);
        if (user == null || !PasswordUtil.matches(String.valueOf(user.get("salt")), oldPassword, String.valueOf(user.get("passwordHash")))) {
            throw BizException.of(10001, "原密码不正确");
        }
        String salt = PasswordUtil.salt();
        db.update("UPDATE sys_user SET password_hash=?, salt=?, fail_count=0, locked_until=NULL, updated_at=? WHERE account=?",
                PasswordUtil.hash(salt, newPassword), salt, support.ts(), account);
        support.log("系统", "修改密码", account, null, "本人修改");
        return Map.of("account", account, "changed", true);
    }

    public Map<String, Object> me() {
        CurrentUser user = Auth.get();
        List<String> menus = new ArrayList<>();
        if (user.admin()) {
            menus.addAll(db.list("SELECT code FROM sys_menu ORDER BY sort_no").stream().map(m -> String.valueOf(m.get("code"))).toList());
        } else {
            StringBuilder in = new StringBuilder();
            List<Object> args = new ArrayList<>();
            int i = 0;
            for (String role : user.roles) {
                if (i++ > 0) {
                    in.append(",");
                }
                in.append("?");
                args.add(role);
            }
            if (args.isEmpty()) {
                return Map.of("account", user.account, "userName", user.name, "roles", List.of(), "menus", List.of());
            }
            menus.addAll(db.list("SELECT DISTINCT m.code, m.sort_no FROM sys_menu m JOIN sys_role_menu rm ON rm.menu_code=m.code WHERE rm.role_code IN (" + in + ") ORDER BY m.sort_no", args.toArray())
                    .stream().map(m -> String.valueOf(m.get("code"))).toList());
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("account", user.account);
        data.put("userName", user.name);
        data.put("deptCode", user.dept);
        data.put("teamCode", user.team);
        data.put("dataScope", user.scope);
        data.put("roles", user.roles);
        data.put("menus", menus);
        data.put("priceVisible", user.priceVisible);
        return data;
    }

    public List<Map<String, Object>> dict(String type) {
        return db.list("SELECT code, name, sort_no FROM sys_dict WHERE dict_type=? ORDER BY sort_no", type);
    }

    @Transactional
    public void unlock(String account) {
        Auth.require("ADMIN");
        int n = db.update("UPDATE sys_user SET fail_count=0, locked_until=NULL, status='ENABLED' WHERE account=?", account);
        if (n == 0) {
            throw BizException.of(10001, "用户不存在");
        }
        support.log("系统", "解锁", account, null, "ENABLED");
    }

    @Transactional
    public void saveUser(Map<String, Object> body) {
        Auth.require("ADMIN");
        String account = Vals.req(body, "account", "账号");
        if (account.length() < 4 || account.length() > 32) {
            throw BizException.of(10001, "登录账号长度须为 4 至 32");
        }
        String name = Vals.req(body, "userName", "姓名");
        String scope = Vals.req(body, "dataScope", "数据范围");
        if (!List.of("SELF", "DEPT", "COMPANY").contains(scope)) {
            throw BizException.of(10001, "数据范围只能是本人、本部门或全公司");
        }
        Map<String, Object> exists = db.one("SELECT id FROM sys_user WHERE account=?", account);
        String raw = Vals.str(body, "password");
        if (exists == null) {
            if (raw == null) {
                raw = "Init@2026";
            }
            checkStrength(raw);
            String salt = PasswordUtil.salt();
            db.update("""
                    INSERT INTO sys_user(id, account, password_hash, salt, user_name, dept_code, team_code, data_scope, status, fail_count, created_at, updated_at)
                    VALUES (?,?,?,?,?,?,?,?,'ENABLED',0,?,?)
                    """, Ids.next(), account, PasswordUtil.hash(salt, raw), salt, name, Vals.str(body, "deptCode"), Vals.str(body, "teamCode"), scope, support.ts(), support.ts());
        } else {
            db.update("UPDATE sys_user SET user_name=?, dept_code=?, team_code=?, data_scope=?, updated_at=? WHERE account=?",
                    name, Vals.str(body, "deptCode"), Vals.str(body, "teamCode"), scope, support.ts(), account);
            if (raw != null) {
                checkStrength(raw);
                String salt = PasswordUtil.salt();
                db.update("UPDATE sys_user SET password_hash=?, salt=?, fail_count=0, locked_until=NULL WHERE account=?",
                        PasswordUtil.hash(salt, raw), salt, account);
            }
        }
        if (body.get("roles") instanceof List<?> roles) {
            Map<String, Object> user = db.one("SELECT id FROM sys_user WHERE account=?", account);
            db.update("DELETE FROM sys_user_role WHERE user_id=?", Long.valueOf(String.valueOf(user.get("id"))));
            for (Object role : roles) {
                String code = String.valueOf(role);
                if (db.one("SELECT code FROM sys_role WHERE code=?", code) == null) {
                    throw BizException.of(10001, "角色不存在：" + code);
                }
                db.update("INSERT INTO sys_user_role(user_id, role_code) VALUES (?,?)", Long.valueOf(String.valueOf(user.get("id"))), code);
            }
        }
        support.log("系统", "保存用户", account, null, name);
    }

    public List<Map<String, Object>> users() {
        Auth.require("ADMIN");
        List<Map<String, Object>> rows = db.list("SELECT id, account, user_name, dept_code, team_code, data_scope, status, fail_count FROM sys_user ORDER BY account");
        for (Map<String, Object> row : rows) {
            List<String> roles = db.list("SELECT role_code FROM sys_user_role WHERE user_id=? ORDER BY role_code", Long.valueOf(String.valueOf(row.get("id"))))
                    .stream().map(item -> String.valueOf(item.get("roleCode"))).toList();
            row.put("roles", roles);
        }
        return rows;
    }

    public List<Map<String, Object>> roles() {
        Auth.require("ADMIN");
        List<Map<String, Object>> rows = db.list("SELECT code, name FROM sys_role ORDER BY code");
        for (Map<String, Object> row : rows) {
            List<String> menus = db.list("SELECT menu_code FROM sys_role_menu WHERE role_code=? ORDER BY menu_code", row.get("code"))
                    .stream().map(item -> String.valueOf(item.get("menuCode"))).toList();
            row.put("menus", menus);
        }
        return rows;
    }

    @Transactional
    public Map<String, Object> saveRole(Map<String, Object> body) {
        Auth.require("ADMIN");
        String code = Vals.req(body, "code", "角色编码");
        String name = Vals.req(body, "name", "角色名称");
        if (!code.matches("[A-Za-z][A-Za-z0-9_]{1,31}")) {
            throw BizException.of(10001, "角色编码须以字母开头，只能包含字母、数字和下划线");
        }
        if (db.one("SELECT code FROM sys_role WHERE code=?", code) == null) {
            db.update("INSERT INTO sys_role(code, name) VALUES (?,?)", code, name);
        } else {
            db.update("UPDATE sys_role SET name=? WHERE code=?", name, code);
        }
        if (body.get("menus") instanceof List<?> menus) {
            db.update("DELETE FROM sys_role_menu WHERE role_code=?", code);
            for (Object menu : menus) {
                String menuCode = String.valueOf(menu);
                if (db.one("SELECT code FROM sys_menu WHERE code=?", menuCode) == null) {
                    throw BizException.of(10001, "菜单不存在：" + menuCode);
                }
                db.update("INSERT INTO sys_role_menu(role_code, menu_code) VALUES (?,?)", code, menuCode);
            }
        }
        support.log("系统", "保存角色", code, null, name);
        return Map.of("code", code, "name", name);
    }

    public Map<String, Object> pref() {
        Map<String, Object> row = db.one("SELECT * FROM sys_pref WHERE user_account=?", Auth.get().account);
        if (row != null) {
            return row;
        }
        return Map.of("pageSize", 20, "subscribe", "ALL", "remindMode", "SITE", "columnsJson", "[\"todo\",\"message\",\"ar\",\"ap\",\"stock\",\"report\"]");
    }

    @Transactional
    public void savePref(Map<String, Object> body) {
        int pageSize = body.get("pageSize") == null ? 20 : Vals.integer(body.get("pageSize"));
        if (pageSize != 20 && pageSize != 50 && pageSize != 100) {
            throw BizException.of(10001, "每页条数只能是 20、50 或 100");
        }
        String columns = Vals.str(body, "columnsJson");
        String subscribe = Vals.str(body, "subscribe");
        String remind = Vals.str(body, "remindMode");
        int n = db.update("UPDATE sys_pref SET columns_json=?, page_size=?, subscribe=?, remind_mode=? WHERE user_account=?",
                columns, pageSize, subscribe, remind, Auth.get().account);
        if (n == 0) {
            db.update("INSERT INTO sys_pref(user_account, columns_json, page_size, subscribe, remind_mode) VALUES (?,?,?,?,?)",
                    Auth.get().account, columns, pageSize, subscribe, remind);
        }
    }

    @Transactional
    public int importBom(List<Map<String, Object>> rows) {
        Auth.require("ADMIN");
        if (rows == null || rows.isEmpty()) {
            throw BizException.of(10001, "导入内容不能为空");
        }
        String batch = support.nextNo("BOM");
        Map<String, Long> parents = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String parent = Vals.req(row, "parentCode", "父项物料");
            String child = Vals.req(row, "childCode", "子项物料");
            support.mustMaterial(parent);
            support.mustMaterial(child);
            BigDecimal qty = Vals.qty(row.get("stdQty"), "标准用量");
            BigDecimal loss = row.get("lossRate") == null ? BigDecimal.ZERO.setScale(4, java.math.RoundingMode.UNNECESSARY) : Vals.num(row.get("lossRate"), "损耗率", 4, true);
            db.update("UPDATE md_bom SET status='DISABLED' WHERE parent_code=? AND status='ENABLED'", parent);
            Long bomId = parents.get(parent);
            if (bomId == null) {
                bomId = Ids.next();
                parents.put(parent, bomId);
                db.update("INSERT INTO md_bom(id, parent_code, import_batch, status, created_by, created_at) VALUES (?,?,?,'ENABLED',?,?)",
                        bomId, parent, batch, Auth.get().account, support.ts());
            }
            db.update("INSERT INTO md_bom_item(id, bom_id, child_code, std_qty, loss_rate, effective_date) VALUES (?,?,?,?,?,?)",
                    Ids.next(), bomId, child, qty, loss, java.sql.Date.valueOf(Vals.today()));
        }
        support.log("系统", "导入物料清单", batch, null, String.valueOf(rows.size()));
        return rows.size();
    }

    public Map<String, Object> page(String select, String fromWhere, String order, int pageNum, int pageSize, List<Object> args) {
        Map<String, Object> page = db.page(select, fromWhere, order, pageNum, pageSize, args);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) page.get("list");
        support.fillNames(rows);
        return page;
    }

    public List<Map<String, Object>> list(String sql, Object... args) {
        List<Map<String, Object>> rows = db.list(sql, args);
        support.fillNames(rows);
        return rows;
    }

    public Map<String, Object> one(String sql, Object... args) {
        return db.one(sql, args);
    }

    public int exec(String sql, Object... args) {
        return db.update(sql, args);
    }

    public void saveMaster(String table, Map<String, Object> body, List<String> fields) {
        Auth.require("ADMIN", "PURCHASER", "SALES");
        String code = Vals.req(body, "code", "编码");
        Map<String, Object> exists = db.one("SELECT code FROM " + table + " WHERE code=?", code);
        if (exists == null) {
            StringBuilder cols = new StringBuilder("id, code, created_by, created_at, updated_by, updated_at, version, deleted");
            StringBuilder marks = new StringBuilder("?,?,?,?,?,?,1,FALSE");
            List<Object> args = new ArrayList<>();
            args.add(Ids.next());
            args.add(code);
            args.add(Auth.get().account);
            args.add(support.ts());
            args.add(Auth.get().account);
            args.add(support.ts());
            for (String field : fields) {
                cols.append(", ").append(field);
                marks.append(",?");
                args.add(body.get(camel(field)));
            }
            db.jdbc().update("INSERT INTO " + table + "(" + cols + ") VALUES (" + marks + ")", args.toArray());
        } else {
            StringBuilder sql = new StringBuilder("UPDATE " + table + " SET updated_by=?, updated_at=?, version=version+1");
            List<Object> args = new ArrayList<>();
            args.add(Auth.get().account);
            args.add(support.ts());
            for (String field : fields) {
                if (body.containsKey(camel(field))) {
                    sql.append(", ").append(field).append("=?");
                    args.add(body.get(camel(field)));
                }
            }
            sql.append(" WHERE code=?");
            args.add(code);
            db.jdbc().update(sql.toString(), args.toArray());
        }
        support.log("档案", "保存", table + ":" + code, null, Vals.str(body, "name"));
    }

    private static String camel(String field) {
        StringBuilder b = new StringBuilder();
        boolean up = false;
        for (char c : field.toCharArray()) {
            if (c == '_') {
                up = true;
                continue;
            }
            b.append(up ? Character.toUpperCase(c) : c);
            up = false;
        }
        return b.toString();
    }

    public Map<String, Object> indicators() {
        String account = Auth.get().account;
        Map<String, Object> todo = db.one("SELECT COUNT(1) c FROM sys_todo WHERE user_account=? AND status='OPEN'", account);
        Map<String, Object> msg = db.one("SELECT COUNT(1) c FROM sys_message WHERE user_account=? AND read_flag=FALSE", account);
        Map<String, Object> ar = db.one("SELECT COALESCE(SUM(amount-settled_amount),0) c FROM fi_ar_ap WHERE direction='AR' AND status='OPEN'");
        Map<String, Object> ap = db.one("SELECT COALESCE(SUM(amount-settled_amount),0) c FROM fi_ar_ap WHERE direction='AP' AND status='OPEN'");
        Map<String, Object> stock = db.one("SELECT COALESCE(SUM(amount),0) c FROM wm_balance");
        Map<String, Object> report = db.one("SELECT COUNT(1) c FROM pr_work_report WHERE status='SUBMITTED' AND created_at>=?",
                java.sql.Timestamp.valueOf(Vals.today().atStartOfDay()));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("todo", Vals.integer(todo.get("c")));
        data.put("message", Vals.integer(msg.get("c")));
        data.put("arAmount", Vals.dec(ar.get("c")));
        data.put("apAmount", Vals.dec(ap.get("c")));
        data.put("stockAmount", Vals.dec(stock.get("c")));
        data.put("todayReport", Vals.integer(report.get("c")));
        return data;
    }
}
