package com.sharpchf.idc.web;

import com.sharpchf.idc.common.ApiResult;
import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.svc.BarcodeSvc;
import com.sharpchf.idc.svc.FiSvc;
import com.sharpchf.idc.svc.MakeSvc;
import com.sharpchf.idc.svc.QcSvc;
import com.sharpchf.idc.svc.RateLimiter;
import com.sharpchf.idc.svc.ReportSvc;
import com.sharpchf.idc.svc.StockSvc;
import com.sharpchf.idc.svc.SupportSvc;
import com.sharpchf.idc.svc.SystemSvc;
import com.sharpchf.idc.svc.TradeSvc;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
public class IdcController {
    private final SystemSvc system;
    private final SupportSvc support;
    private final TradeSvc trade;
    private final StockSvc stock;
    private final MakeSvc make;
    private final QcSvc quality;
    private final FiSvc finance;
    private final ReportSvc report;
    private final BarcodeSvc barcode;
    private final RateLimiter limiter;

    public IdcController(SystemSvc system, SupportSvc support, TradeSvc trade, StockSvc stock, MakeSvc make,
                         QcSvc quality, FiSvc finance, ReportSvc report, BarcodeSvc barcode, RateLimiter limiter) {
        this.system = system;
        this.support = support;
        this.trade = trade;
        this.stock = stock;
        this.make = make;
        this.quality = quality;
        this.finance = finance;
        this.report = report;
        this.barcode = barcode;
        this.limiter = limiter;
    }

    @GetMapping("/api/health")
    public ApiResult health() {
        return ApiResult.ok(Map.of("name", "综合数据中心系统", "status", "UP"));
    }

    @PostMapping("/api/sys/auth/login")
    public ApiResult login(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ApiResult.ok(system.login(body, Vals.client(body, request), request.getHeader("User-Agent")));
    }

    @GetMapping("/api/sys/me")
    public ApiResult me() { return ApiResult.ok(system.me()); }

    @PostMapping("/api/sys/password")
    public ApiResult changePassword(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(system.changePassword(body));
    }

    @GetMapping("/api/sys/dict/{type}")
    public ApiResult dict(@PathVariable String type) { return ApiResult.ok(system.dict(type)); }

    @GetMapping("/api/sys/users")
    public ApiResult users(@RequestParam(required = false) String orgCode) {
        Auth.require("ADMIN");
        Vals.requireListScope(orgCode);
        return ApiResult.ok(system.users());
    }

    @GetMapping("/api/sys/roles")
    public ApiResult roles() {
        return ApiResult.ok(system.roles());
    }

    @PostMapping("/api/sys/roles")
    public ApiResult saveRole(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(system.saveRole(body));
    }

    @GetMapping("/api/sys/menus")
    public ApiResult menus() {
        Auth.require("ADMIN");
        return ApiResult.ok(system.list("SELECT code, name, path, sort_no FROM sys_menu ORDER BY sort_no"));
    }

    @PostMapping("/api/sys/users")
    public ApiResult saveUser(@RequestBody Map<String, Object> body) {
        system.saveUser(body);
        return ApiResult.ok(Map.of("account", body.get("account")));
    }

    @PostMapping("/api/sys/users/{account}/unlock")
    public ApiResult unlock(@PathVariable String account) {
        system.unlock(account);
        return ApiResult.ok(Map.of("account", account));
    }

    @GetMapping("/api/sys/logs")
    public ApiResult logs(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String orgCode,
                          @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        Auth.require("ADMIN");
        Vals.requireListScope(dateFrom, orgCode);
        StringBuilder where = new StringBuilder(" FROM sys_log WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (dateFrom != null && !dateFrom.isBlank()) {
            where.append(" AND created_at>=?");
            args.add(java.sql.Timestamp.valueOf(LocalDate.parse(dateFrom).atStartOfDay()));
        }
        return ApiResult.ok(system.page("SELECT *", where.toString(), "created_at DESC, id DESC", Vals.pageNum(pageNum), Vals.pageSize(pageSize), args));
    }

    @GetMapping("/api/sys/params")
    public ApiResult params() {
        Auth.require("ADMIN");
        return ApiResult.ok(system.list("SELECT * FROM sys_param ORDER BY param_key"));
    }

    @PutMapping("/api/sys/params")
    public ApiResult saveParam(@RequestBody Map<String, Object> body) {
        Auth.require("ADMIN");
        String key = Vals.req(body, "paramKey", "参数");
        String value = Vals.req(body, "paramValue", "参数值");
        int n = system.exec("UPDATE sys_param SET param_value=? WHERE param_key=?", value, key);
        if (n == 0) {
            throw BizException.of(10001, "参数不存在");
        }
        support.log("系统", "改参数", key, null, value);
        return ApiResult.ok(Map.of("paramKey", key, "paramValue", value));
    }

    @GetMapping("/api/sys/pref")
    public ApiResult pref() { return ApiResult.ok(system.pref()); }

    @PutMapping("/api/sys/pref")
    public ApiResult savePref(@RequestBody Map<String, Object> body) {
        system.savePref(body);
        return ApiResult.ok(system.pref());
    }

    @PostMapping("/api/sys/import/bom")
    public ApiResult importBom(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) body.get("rows");
        return ApiResult.ok(Map.of("count", system.importBom(rows)));
    }

    @GetMapping("/api/md/prices")
    public ApiResult prices(@RequestParam(required = false) String orgCode) {
        Vals.requireListScope(orgCode);
        return ApiResult.ok(system.list("SELECT * FROM md_price ORDER BY id DESC"));
    }

    @PostMapping("/api/md/prices")
    public ApiResult savePrice(@RequestBody Map<String, Object> body) {
        Auth.require("PURCHASER", "SALES");
        String material = Vals.req(body, "materialCode", "物料");
        support.mustMaterial(material);
        system.exec("""
                INSERT INTO md_price(id, target_type, target_code, material_code, agree_price, floor_price, rebate_rule, valid_from, valid_to, status)
                VALUES (?,?,?,?,?,?,?,?,?,'ENABLED')
                """, Ids.next(), Vals.req(body, "targetType", "适用对象"), Vals.req(body, "targetCode", "对象编码"), material,
                body.get("agreePrice") == null ? null : Vals.price(body.get("agreePrice"), "协议价"),
                body.get("floorPrice") == null ? null : Vals.price(body.get("floorPrice"), "价格下限"),
                Vals.str(body, "rebateRule"), dateOrNull(body.get("validFrom")), dateOrNull(body.get("validTo")));
        return ApiResult.ok(Map.of("materialCode", material));
    }

    @GetMapping("/api/md/boms")
    public ApiResult boms(@RequestParam(required = false) String orgCode, @RequestParam(required = false) String parentCode) {
        Vals.requireListScope(orgCode, parentCode);
        String sql = """
                SELECT b.parent_code, b.import_batch, b.status, i.child_code, i.std_qty, i.loss_rate
                FROM md_bom b JOIN md_bom_item i ON i.bom_id=b.id WHERE b.status='ENABLED'
                """;
        if (parentCode != null && !parentCode.isBlank()) {
            return ApiResult.ok(system.list(sql + " AND b.parent_code=? ORDER BY i.child_code", parentCode));
        }
        return ApiResult.ok(system.list(sql + " ORDER BY b.parent_code"));
    }

    @GetMapping("/api/md/{kind}")
    public ApiResult masters(@PathVariable String kind, @RequestParam(required = false) String orgCode,
                             @RequestParam(required = false) String keyword) {
        Vals.requireListScope(orgCode);
        String sql = "SELECT * FROM " + masterTable(kind) + " WHERE deleted=FALSE";
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sql += " AND (code LIKE ? OR name LIKE ?)";
            args.add("%" + keyword + "%");
            args.add("%" + keyword + "%");
        }
        return ApiResult.ok(system.list(sql + " ORDER BY code", args.toArray()));
    }

    @PostMapping("/api/md/{kind}")
    public ApiResult saveMaster(@PathVariable String kind, @RequestBody Map<String, Object> body) {
        if ("suppliers".equals(kind)) {
            Auth.require("PURCHASER");
        } else if ("customers".equals(kind)) {
            Auth.require("SALES");
        } else {
            Auth.require("ADMIN");
        }
        normalizeFlags(body);
        system.saveMaster(masterTable(kind), body, masterFields(kind));
        return ApiResult.ok(Map.of("code", body.get("code")));
    }

    @PostMapping("/api/pu/order")
    public ApiResult createPo(@RequestBody Map<String, Object> body) { return ApiResult.ok(trade.createPo(body)); }

    @GetMapping("/api/pu/order")
    public ApiResult listPo(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String dateTo,
                            @RequestParam(required = false) String orgCode, @RequestParam(required = false) String status,
                            @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        return ApiResult.ok(billPage("pu_order", "supplier_code", dateFrom, dateTo, orgCode, status, pageNum, pageSize));
    }

    @GetMapping("/api/pu/order/{billNo}")
    public ApiResult po(@PathVariable String billNo) {
        Map<String, Object> bill = trade.mustPo(billNo);
        bill.put("items", system.list("SELECT * FROM pu_order_d WHERE bill_no=? ORDER BY line_no", billNo));
        return ApiResult.ok(bill);
    }

    @DeleteMapping("/api/pu/order/{billNo}")
    public ApiResult deletePo(@PathVariable String billNo) {
        trade.deletePo(billNo);
        return ApiResult.ok(Map.of("billNo", billNo));
    }

    @PostMapping("/api/pu/arrival")
    public ApiResult arrival(@RequestBody Map<String, Object> body) { return ApiResult.ok(trade.arrive(body)); }

    @GetMapping("/api/pu/arrival")
    public ApiResult arrivals(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String orgCode,
                              @RequestParam(required = false) String poNo) {
        Vals.requireListScope(dateFrom, orgCode, poNo);
        String sql = "SELECT * FROM pu_arrival WHERE 1=1";
        List<Object> args = new ArrayList<>();
        if (poNo != null && !poNo.isBlank()) {
            sql += " AND po_no=?";
            args.add(poNo);
        }
        if (dateFrom != null && !dateFrom.isBlank()) {
            sql += " AND created_at>=?";
            args.add(java.sql.Timestamp.valueOf(LocalDate.parse(dateFrom).atStartOfDay()));
        }
        return ApiResult.ok(system.list(sql + " ORDER BY id DESC", args.toArray()));
    }

    @PostMapping("/api/sd/order")
    public ApiResult createSo(@RequestBody Map<String, Object> body) { return ApiResult.ok(trade.createSo(body)); }

    @PutMapping("/api/sd/order/{billNo}")
    public ApiResult updateSo(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(trade.updateSo(billNo, body));
    }

    @GetMapping("/api/sd/order")
    public ApiResult listSo(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String dateTo,
                            @RequestParam(required = false) String orgCode, @RequestParam(required = false) String status,
                            @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        return ApiResult.ok(billPage("sd_order", "customer_code", dateFrom, dateTo, orgCode, status, pageNum, pageSize));
    }

    @GetMapping("/api/sd/order/{billNo}")
    public ApiResult so(@PathVariable String billNo) {
        Map<String, Object> bill = trade.mustSo(billNo);
        bill.put("items", system.list("SELECT * FROM sd_order_d WHERE bill_no=? ORDER BY line_no", billNo));
        return ApiResult.ok(bill);
    }

    @DeleteMapping("/api/sd/order/{billNo}")
    public ApiResult deleteSo(@PathVariable String billNo) {
        trade.deleteSo(billNo);
        return ApiResult.ok(Map.of("billNo", billNo));
    }

    @PostMapping("/api/sd/order/{billNo}/outbound")
    public ApiResult ship(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(Map.of("billNo", trade.ship(billNo, body), "status", "DRAFT"));
    }

    @PostMapping("/api/sd/order/{billNo}/production")
    public ApiResult toMo(@PathVariable String billNo) {
        return ApiResult.ok(Map.of("orderNo", make.fromSales(billNo), "status", "DRAFT"));
    }

    @PostMapping("/api/sd/return")
    public ApiResult salesReturn(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(Map.of("billNo", trade.salesReturn(body), "status", "DRAFT"));
    }

    @PostMapping("/api/sdp/bill/action")
    public ApiResult action(@RequestBody Map<String, Object> body) {
        String type = Vals.req(body, "billType", "单据类型");
        String billNo = Vals.req(body, "billNo", "单据号");
        String action = Vals.req(body, "action", "动作");
        String reason = Vals.str(body, "reason");
        switch (type) {
            case "PO" -> poAction(billNo, action, reason);
            case "SO" -> soAction(billNo, action, reason);
            case "MO" -> moAction(billNo, action, reason);
            case "WI", "WO", "MI", "PI", "RI", "TF", "PD" -> wmAction(billNo, action, reason);
            default -> throw BizException.of(10001, "不支持的单据类型 " + type);
        }
        Map<String, Object> bill = "PO".equals(type) ? trade.mustPo(billNo)
                : "SO".equals(type) ? trade.mustSo(billNo)
                : "MO".equals(type) ? make.must(billNo)
                : stock.mustBill(billNo);
        return ApiResult.ok(Map.of("billNo", billNo, "status", bill.get("status"), "stockChanged", List.of("WI", "WO", "MI", "PI", "RI", "TF", "PD").contains(type) && "AUDIT".equals(action), "ledgerRows", 0));
    }

    @PostMapping("/api/wm/bill")
    public ApiResult createBill(@RequestBody Map<String, Object> body) {
        Auth.require("WAREHOUSE", "WH_LEAD");
        String type = Vals.req(body, "billType", "单据类型");
        return ApiResult.ok(Map.of("billNo", stock.createBill(type, Vals.str(body, "warehouseCode"), Vals.str(body, "counterWh"),
                Vals.str(body, "partnerCode"), Vals.str(body, "partnerType"), Vals.str(body, "sourceBill"), Vals.str(body, "sourceType"),
                Vals.str(body, "remark"), toLines(body)), "status", "DRAFT"));
    }

    @PostMapping("/api/wm/transfer")
    public ApiResult transfer(@RequestBody Map<String, Object> body) {
        Auth.require("WAREHOUSE", "WH_LEAD");
        String billNo = stock.createBill("TF", Vals.req(body, "warehouseCode", "调出仓库"), Vals.req(body, "counterWh", "调入仓库"),
                null, null, null, null, Vals.str(body, "remark"), toLines(body));
        return ApiResult.ok(Map.of("billNo", billNo, "status", "DRAFT"));
    }

    @PostMapping("/api/wm/count")
    public ApiResult count(@RequestBody Map<String, Object> body) {
        Auth.require("WAREHOUSE", "WH_LEAD");
        String billNo = stock.createBill("PD", Vals.req(body, "warehouseCode", "仓库"), null, null, null, null, null, Vals.str(body, "remark"), toLines(body));
        return ApiResult.ok(Map.of("billNo", billNo, "status", "DRAFT"));
    }

    @GetMapping("/api/wm/bill")
    public ApiResult bills(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String dateTo,
                           @RequestParam(required = false) String orgCode, @RequestParam(required = false) String billType,
                           @RequestParam(required = false) String status,
                           @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        Vals.requireListScope(dateFrom, orgCode, billType);
        StringBuilder where = new StringBuilder(" FROM wm_bill WHERE deleted=FALSE");
        List<Object> args = new ArrayList<>();
        support.scope(where, args, "created_by", "dept_code");
        if (dateFrom != null && !dateFrom.isBlank()) {
            where.append(" AND created_at>=?");
            args.add(java.sql.Timestamp.valueOf(LocalDate.parse(dateFrom).atStartOfDay()));
        }
        if (dateTo != null && !dateTo.isBlank()) {
            where.append(" AND created_at<?");
            args.add(java.sql.Timestamp.valueOf(LocalDate.parse(dateTo).plusDays(1).atStartOfDay()));
        }
        if (billType != null && !billType.isBlank()) {
            where.append(" AND bill_type=?");
            args.add(billType);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status=?");
            args.add(status);
        }
        return ApiResult.ok(system.page("SELECT *", where.toString(), "id DESC", Vals.pageNum(pageNum), Vals.pageSize(pageSize), args));
    }

    @GetMapping("/api/wm/bill/{billNo}")
    public ApiResult bill(@PathVariable String billNo) {
        Map<String, Object> head = stock.mustBill(billNo);
        head.put("items", stock.lines(billNo));
        return ApiResult.ok(head);
    }

    @PostMapping("/api/wm/bill/{billNo}/audit")
    public ApiResult auditBill(@PathVariable String billNo) { return ApiResult.ok(stock.audit(billNo)); }

    @DeleteMapping("/api/wm/bill/{billNo}")
    public ApiResult deleteBill(@PathVariable String billNo) {
        stock.deleteDraft(billNo);
        return ApiResult.ok(Map.of("billNo", billNo));
    }

    @GetMapping("/api/wm/stock/available")
    public ApiResult available(@RequestParam String materialCode, @RequestParam String warehouseCode,
                               @RequestParam(required = false) String batchNo) {
        return ApiResult.ok(stock.available(materialCode, warehouseCode, batchNo));
    }

    @PostMapping("/api/wm/stock/lock")
    public ApiResult lock(@RequestBody Map<String, Object> body) {
        Auth.require("SALES", "PRODUCER");
        return ApiResult.ok(stock.lock(Vals.req(body, "sourceBill", "来源单号"), Vals.integer(body.get("lineNo")),
                Vals.req(body, "materialCode", "物料"), Vals.req(body, "warehouseCode", "仓库"), Vals.qty(body.get("qty"), "数量")));
    }

    @GetMapping("/api/wm/stock/balance")
    public ApiResult balance(@RequestParam(required = false) String orgCode, @RequestParam(required = false) String warehouseCode,
                             @RequestParam(required = false) String materialCode,
                             @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        Vals.requireListScope(orgCode, warehouseCode, materialCode);
        StringBuilder where = new StringBuilder(" FROM wm_balance WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (warehouseCode != null && !warehouseCode.isBlank()) {
            where.append(" AND warehouse_code=?");
            args.add(warehouseCode);
        }
        if (materialCode != null && !materialCode.isBlank()) {
            where.append(" AND material_code=?");
            args.add(materialCode);
        }
        return ApiResult.ok(system.page("SELECT *, on_hand-locked_qty AS available_qty", where.toString(), "material_code", Vals.pageNum(pageNum), Vals.pageSize(pageSize), args));
    }

    @GetMapping("/api/wm/ledger")
    public ApiResult ledger(@RequestParam String periodFrom, @RequestParam String periodTo,
                            @RequestParam(required = false) String materialCode, @RequestParam(required = false) String warehouseCode,
                            @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        Vals.requireListScope(periodFrom);
        StringBuilder where = new StringBuilder(" FROM wm_ledger WHERE occurred_at>=? AND occurred_at<?");
        List<Object> args = new ArrayList<>();
        args.add(java.sql.Timestamp.valueOf(LocalDate.parse(periodFrom).atStartOfDay()));
        args.add(java.sql.Timestamp.valueOf(LocalDate.parse(periodTo).plusDays(1).atStartOfDay()));
        if (materialCode != null && !materialCode.isBlank()) {
            where.append(" AND material_code=?");
            args.add(materialCode);
        }
        if (warehouseCode != null && !warehouseCode.isBlank()) {
            where.append(" AND warehouse_code=?");
            args.add(warehouseCode);
        }
        return ApiResult.ok(system.page("SELECT *", where.toString(), "occurred_at, id", Vals.pageNum(pageNum), Vals.pageSize(pageSize), args));
    }

    @GetMapping("/api/wm/summary")
    public ApiResult summary(@RequestParam String periodFrom, @RequestParam String periodTo,
                             @RequestParam(required = false) String warehouseCode, @RequestParam(required = false) String materialCode,
                             @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        return ApiResult.ok(report.summary(LocalDate.parse(periodFrom), LocalDate.parse(periodTo), warehouseCode, materialCode, Vals.pageNum(pageNum), Vals.pageSize(pageSize)));
    }

    @PostMapping("/api/pr/order")
    public ApiResult createMo(@RequestBody Map<String, Object> body) { return ApiResult.ok(make.create(body)); }

    @GetMapping("/api/pr/order")
    public ApiResult listMo(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String orgCode,
                            @RequestParam(required = false) String status,
                            @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        Vals.requireListScope(dateFrom, orgCode);
        StringBuilder where = new StringBuilder(" FROM pr_order WHERE deleted=FALSE");
        List<Object> args = new ArrayList<>();
        if (dateFrom != null && !dateFrom.isBlank()) {
            where.append(" AND created_at>=?");
            args.add(java.sql.Timestamp.valueOf(LocalDate.parse(dateFrom).atStartOfDay()));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status=?");
            args.add(status);
        }
        return ApiResult.ok(system.page("SELECT *", where.toString(), "id DESC", Vals.pageNum(pageNum), Vals.pageSize(pageSize), args));
    }

    @GetMapping("/api/pr/order/{billNo}")
    public ApiResult mo(@PathVariable String billNo) { return ApiResult.ok(make.detail(billNo)); }

    @PostMapping("/api/pr/order/{billNo}/issue")
    public ApiResult issue(@PathVariable String billNo, @RequestBody(required = false) Map<String, Object> body) {
        return ApiResult.ok(Map.of("billNo", make.issue(billNo, body == null ? Map.of() : body), "status", "DRAFT"));
    }

    @PostMapping("/api/pr/order/{billNo}/inbound")
    public ApiResult prodIn(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(Map.of("billNo", make.inbound(billNo, body), "status", "DRAFT"));
    }

    @PostMapping("/api/pr/work-report")
    public ApiResult reportWork(@RequestBody Map<String, Object> body) {
        limiter.hit("report");
        return ApiResult.ok(make.report(body));
    }

    @GetMapping("/api/pr/work-report")
    public ApiResult reports(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String orgCode,
                             @RequestParam(required = false) String orderNo,
                             @RequestParam(defaultValue = "1") String pageNum, @RequestParam(defaultValue = "20") String pageSize) {
        Vals.requireListScope(dateFrom, orgCode, orderNo);
        StringBuilder where = new StringBuilder(" FROM pr_work_report WHERE 1=1");
        List<Object> args = new ArrayList<>();
        var user = Auth.get();
        if (!user.admin() && !"COMPANY".equals(user.scope)) {
            where.append(" AND (worker_code=? OR team_code=?)");
            args.add(user.account);
            args.add(user.team);
        }
        if (dateFrom != null && !dateFrom.isBlank()) {
            where.append(" AND created_at>=?");
            args.add(java.sql.Timestamp.valueOf(LocalDate.parse(dateFrom).atStartOfDay()));
        }
        if (orderNo != null && !orderNo.isBlank()) {
            where.append(" AND order_no=?");
            args.add(orderNo);
        }
        return ApiResult.ok(system.page("SELECT *", where.toString(), "id DESC", Vals.pageNum(pageNum), Vals.pageSize(pageSize), args));
    }

    @PostMapping("/api/pr/work-report/{reportNo}/withdraw")
    public ApiResult withdrawReport(@PathVariable String reportNo, @RequestBody Map<String, Object> body) {
        make.withdrawReport(reportNo, Vals.str(body, "reason"));
        return ApiResult.ok(Map.of("reportNo", reportNo, "status", "WITHDRAWN"));
    }

    @GetMapping("/api/qc/standards")
    public ApiResult standards(@RequestParam(required = false) String orgCode) {
        Vals.requireListScope(orgCode);
        return ApiResult.ok(system.list("SELECT * FROM qc_standard ORDER BY id DESC"));
    }

    @PostMapping("/api/qc/standards")
    public ApiResult saveStandard(@RequestBody Map<String, Object> body) {
        Auth.require("QC");
        system.exec("""
                INSERT INTO qc_standard(id, material_code, category, item_name, sample_rule, judge_std, status)
                VALUES (?,?,?,?,?,?,'ENABLED')
                """, Ids.next(), Vals.str(body, "materialCode"), Vals.str(body, "category"), Vals.req(body, "itemName", "检验项目"),
                Vals.req(body, "sampleRule", "抽样规则"), Vals.req(body, "judgeStd", "判定标准"));
        return ApiResult.ok(Map.of("itemName", body.get("itemName")));
    }

    @PostMapping("/api/qc/inspection")
    public ApiResult createQc(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(Map.of("billNo", quality.create(body), "status", "SUBMITTED"));
    }

    @GetMapping("/api/qc/inspection")
    public ApiResult inspections(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String orgCode,
                                 @RequestParam(required = false) String inspectType) {
        Vals.requireListScope(dateFrom, orgCode, inspectType);
        String sql = "SELECT * FROM qc_inspection WHERE deleted=FALSE";
        List<Object> args = new ArrayList<>();
        if (inspectType != null && !inspectType.isBlank()) {
            sql += " AND inspect_type=?";
            args.add(inspectType);
        }
        if (dateFrom != null && !dateFrom.isBlank()) {
            sql += " AND created_at>=?";
            args.add(java.sql.Timestamp.valueOf(LocalDate.parse(dateFrom).atStartOfDay()));
        }
        return ApiResult.ok(system.list(sql + " ORDER BY id DESC", args.toArray()));
    }

    @GetMapping("/api/qc/inspection/{billNo}")
    public ApiResult inspection(@PathVariable String billNo) {
        Map<String, Object> bill = quality.must(billNo);
        bill.put("items", system.list("SELECT * FROM qc_inspection_d WHERE bill_no=? ORDER BY line_no", billNo));
        return ApiResult.ok(bill);
    }

    @PostMapping("/api/qc/inspection/{billNo}/conclusion")
    public ApiResult conclude(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(quality.conclude(billNo, body));
    }

    @PostMapping("/api/qc/inspection/{billNo}/authorize")
    public ApiResult authorizeQc(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        quality.authorize(billNo, Vals.str(body, "reason"));
        return ApiResult.ok(Map.of("billNo", billNo, "authorized", true));
    }

    @PostMapping("/api/qc/inspection/{billNo}/void")
    public ApiResult voidQc(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        quality.voidInspection(billNo, Vals.str(body, "reason"));
        return ApiResult.ok(Map.of("billNo", billNo, "status", "VOIDED"));
    }

    @GetMapping("/api/qc/trace")
    public ApiResult trace(@RequestParam(required = false) String batchNo, @RequestParam(required = false) String serialNo) {
        return ApiResult.ok(quality.trace(batchNo, serialNo));
    }

    @GetMapping("/api/fi/arap")
    public ApiResult arap(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String orgCode,
                          @RequestParam(required = false) String direction, @RequestParam(required = false) String partnerCode) {
        Auth.require("FINANCE", "MANAGER");
        Vals.requireListScope(dateFrom, orgCode, partnerCode);
        String sql = "SELECT * FROM fi_ar_ap WHERE status<>'VOID'";
        List<Object> args = new ArrayList<>();
        if (direction != null && !direction.isBlank()) {
            sql += " AND direction=?";
            args.add(direction);
        }
        if (partnerCode != null && !partnerCode.isBlank()) {
            sql += " AND partner_code=?";
            args.add(partnerCode);
        }
        if (dateFrom != null && !dateFrom.isBlank()) {
            sql += " AND bill_date>=?";
            args.add(java.sql.Date.valueOf(dateFrom));
        }
        return ApiResult.ok(system.list(sql + " ORDER BY due_date, id", args.toArray()));
    }

    @PostMapping("/api/fi/payment")
    public ApiResult payment(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(Map.of("billNo", finance.createPayment(body), "status", "DRAFT"));
    }

    @GetMapping("/api/fi/payment")
    public ApiResult payments(@RequestParam(required = false) String dateFrom, @RequestParam(required = false) String orgCode) {
        Auth.require("FINANCE", "MANAGER");
        Vals.requireListScope(dateFrom, orgCode);
        return ApiResult.ok(system.list("SELECT * FROM fi_payment WHERE deleted=FALSE ORDER BY id DESC"));
    }

    @PostMapping("/api/fi/payment/{billNo}/action")
    public ApiResult paymentAction(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(finance.paymentAction(billNo, Vals.req(body, "action", "动作"), Vals.str(body, "reason")));
    }

    @PostMapping("/api/fi/settlement")
    public ApiResult settle(@RequestBody Map<String, Object> body) { return ApiResult.ok(finance.settle(body)); }

    @PostMapping("/api/fi/settlement/auto")
    public ApiResult autoSettle(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(finance.autoSettle(Vals.req(body, "paymentNo", "收付款单号")));
    }

    @PostMapping("/api/fi/settlement/{settleNo}/reverse")
    public ApiResult reverse(@PathVariable String settleNo, @RequestBody Map<String, Object> body) {
        finance.reverse(settleNo, Vals.str(body, "reason"));
        return ApiResult.ok(Map.of("settleNo", settleNo, "status", "REVERSED"));
    }

    @GetMapping("/api/fi/statement")
    public ApiResult statement(@RequestParam String partnerCode, @RequestParam String periodFrom, @RequestParam String periodTo) {
        Auth.require("FINANCE", "MANAGER");
        return ApiResult.ok(finance.statement(partnerCode, LocalDate.parse(periodFrom), LocalDate.parse(periodTo)));
    }

    @GetMapping("/api/fi/aging")
    public ApiResult aging(@RequestParam String statDate, @RequestParam(required = false) String direction) {
        Auth.require("FINANCE", "MANAGER");
        return ApiResult.ok(finance.aging(LocalDate.parse(statDate), direction));
    }

    @PostMapping("/api/bc/scan")
    public ApiResult scan(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(barcode.scan(Vals.req(body, "codeValue", "码值"), Vals.req(body, "scene", "场景")));
    }

    @PostMapping("/api/bc/label/print")
    public ApiResult print(@RequestBody Map<String, Object> body) {
        int copies = body.get("copies") == null ? 1 : Vals.integer(body.get("copies"));
        return ApiResult.ok(barcode.print(Vals.req(body, "productionOrderNo", "生产订单"), Vals.req(body, "opNo", "工序号"), copies));
    }

    @PostMapping("/api/report/export/ar-ap")
    public ApiResult exportAr(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(report.exportAr(Vals.date(body.get("periodFrom"), "期间起"), Vals.date(body.get("periodTo"), "期间止")));
    }

    @PostMapping("/api/report/export/stock")
    public ApiResult exportStock(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(report.exportStock(Vals.date(body.get("periodFrom"), "期间起"), Vals.date(body.get("periodTo"), "期间止"),
                Vals.str(body, "warehouseCode"), Vals.str(body, "materialCode")));
    }

    @GetMapping("/api/report/task/{taskId}")
    public ApiResult task(@PathVariable String taskId) { return ApiResult.ok(report.task(taskId)); }

    @GetMapping("/api/info/todos")
    public ApiResult todos(@RequestParam(required = false) String status, @RequestParam(required = false) String billType,
                           @RequestParam(required = false) String dateFrom) {
        Vals.requireListScope(dateFrom, "HQ");
        String sql = "SELECT * FROM sys_todo WHERE user_account=?";
        List<Object> args = new ArrayList<>();
        args.add(Auth.get().account);
        if (status != null && !status.isBlank()) {
            sql += " AND status=?";
            args.add(status);
        }
        if (billType != null && !billType.isBlank()) {
            sql += " AND bill_type=?";
            args.add(billType);
        }
        return ApiResult.ok(system.list(sql + " ORDER BY id DESC", args.toArray()));
    }

    @GetMapping("/api/info/messages")
    public ApiResult messages(@RequestParam(required = false) String keyword) {
        String sql = "SELECT * FROM sys_message WHERE user_account=?";
        List<Object> args = new ArrayList<>();
        args.add(Auth.get().account);
        if (keyword != null && !keyword.isBlank()) {
            sql += " AND (title LIKE ? OR content LIKE ?)";
            args.add("%" + keyword + "%");
            args.add("%" + keyword + "%");
        }
        return ApiResult.ok(system.list(sql + " ORDER BY id DESC", args.toArray()));
    }

    @PostMapping("/api/info/messages/{id}/read")
    public ApiResult read(@PathVariable String id) {
        system.exec("UPDATE sys_message SET read_flag=TRUE WHERE id=? AND user_account=?", Long.valueOf(id), Auth.get().account);
        return ApiResult.ok(Map.of("id", id, "read", true));
    }

    @GetMapping("/api/info/flow/{billType}/{billNo}")
    public ApiResult flow(@PathVariable String billType, @PathVariable String billNo) {
        return ApiResult.ok(system.list("SELECT * FROM sys_flow_instance WHERE bill_type=? AND bill_no=? ORDER BY node_no, id", billType, billNo));
    }

    @GetMapping("/api/info/flow-def/{billType}")
    public ApiResult flowDef(@PathVariable String billType) {
        return ApiResult.ok(system.list("SELECT * FROM sys_flow_def WHERE bill_type=? ORDER BY node_no", billType));
    }

    @GetMapping("/api/info/indicators")
    public ApiResult indicators() { return ApiResult.ok(system.indicators()); }

    private Map<String, Object> billPage(String table, String partnerCol, String dateFrom, String dateTo, String orgCode, String status, String pageNum, String pageSize) {
        Vals.requireListScope(dateFrom, orgCode);
        StringBuilder where = new StringBuilder(" FROM ").append(table).append(" WHERE deleted=FALSE");
        List<Object> args = new ArrayList<>();
        support.scope(where, args, "created_by", "dept_code");
        if (dateFrom != null && !dateFrom.isBlank()) {
            where.append(" AND order_date>=?");
            args.add(java.sql.Date.valueOf(dateFrom));
        }
        if (dateTo != null && !dateTo.isBlank()) {
            where.append(" AND order_date<=?");
            args.add(java.sql.Date.valueOf(dateTo));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status=?");
            args.add(status);
        }
        return system.page("SELECT *", where.toString(), "id DESC", Vals.pageNum(pageNum), Vals.pageSize(pageSize), args);
    }

    private void poAction(String billNo, String action, String reason) {
        switch (action) {
            case "SUBMIT" -> trade.submitPo(billNo);
            case "WITHDRAW" -> trade.withdrawPo(billNo);
            case "AUDIT" -> trade.auditPo(billNo);
            case "UNAUDIT" -> trade.unauditPo(billNo, reason);
            case "VOID" -> trade.voidPo(billNo, reason);
            case "CLOSE" -> trade.closePo(billNo);
            default -> throw BizException.of(10001, "不支持的动作");
        }
    }

    private void soAction(String billNo, String action, String reason) {
        switch (action) {
            case "SUBMIT" -> trade.submitSo(billNo);
            case "WITHDRAW" -> trade.withdrawSo(billNo);
            case "AUDIT" -> trade.auditSo(billNo);
            case "UNAUDIT" -> trade.unauditSo(billNo, reason);
            case "VOID" -> trade.voidSo(billNo, reason);
            case "CLOSE" -> trade.closeSo(billNo);
            default -> throw BizException.of(10001, "不支持的动作");
        }
    }

    private void moAction(String billNo, String action, String reason) {
        switch (action) {
            case "SUBMIT" -> make.submit(billNo);
            case "WITHDRAW" -> make.withdraw(billNo);
            case "AUDIT" -> make.audit(billNo);
            case "UNAUDIT" -> make.unaudit(billNo, reason);
            case "CLOSE" -> make.close(billNo);
            default -> throw BizException.of(10001, "不支持的动作");
        }
    }

    private void wmAction(String billNo, String action, String reason) {
        switch (action) {
            case "SUBMIT" -> stock.submit(billNo);
            case "AUDIT" -> stock.audit(billNo);
            case "UNAUDIT" -> stock.unaudit(billNo, reason);
            case "VOID" -> stock.voidBill(billNo, reason);
            default -> throw BizException.of(10001, "不支持的动作");
        }
    }

    private List<StockSvc.Line> toLines(Map<String, Object> body) {
        List<StockSvc.Line> lines = new ArrayList<>();
        for (Map<String, Object> item : Vals.items(body)) {
            BigDecimal price = item.get("price") == null ? BigDecimal.ZERO.setScale(6, java.math.RoundingMode.UNNECESSARY) : Vals.price(item.get("price"), "单价");
            lines.add(new StockSvc.Line(Vals.req(item, "materialCode", "物料"), Vals.str(item, "batchNo"), Vals.str(item, "serialNo"),
                    Vals.qty(item.get("qty"), "数量"), price, Boolean.TRUE.equals(item.get("manual")), null));
        }
        return lines;
    }

    private void normalizeFlags(Map<String, Object> body) {
        for (String key : List.of("batchFlag", "serialFlag", "inspectFlag")) {
            if (body.containsKey(key)) {
                body.put(key, Boolean.parseBoolean(String.valueOf(body.get(key))) || "1".equals(String.valueOf(body.get(key))));
            }
        }
    }

    private String masterTable(String kind) {
        return switch (kind) {
            case "materials" -> "md_material";
            case "suppliers" -> "md_supplier";
            case "customers" -> "md_customer";
            case "warehouses" -> "md_warehouse";
            default -> throw BizException.of(10001, "未知档案类型");
        };
    }

    private List<String> masterFields(String kind) {
        return switch (kind) {
            case "materials" -> List.of("name", "spec", "unit_code", "category", "batch_flag", "serial_flag", "inspect_flag", "default_wh", "over_receive_rate", "safety_stock", "max_stock", "ref_price", "status");
            case "suppliers" -> List.of("name", "supply_scope", "settle_method", "account_days", "contact_name", "phone", "category", "grade", "blacklist", "qualify_note", "status");
            case "customers" -> List.of("name", "credit_limit", "account_days", "settle_method", "price_policy", "contact_name", "phone", "grade", "reconcile_info", "status");
            case "warehouses" -> List.of("name", "wh_type", "manager_name", "status");
            default -> List.of();
        };
    }

    private java.sql.Date dateOrNull(Object v) {
        if (v == null || String.valueOf(v).isBlank()) {
            return null;
        }
        return java.sql.Date.valueOf(LocalDate.parse(String.valueOf(v)));
    }
}
