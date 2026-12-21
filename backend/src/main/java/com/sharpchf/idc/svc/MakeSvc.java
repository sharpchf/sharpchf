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
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class MakeSvc {
    private final Db db;
    private final SupportSvc support;
    private final StockSvc stock;
    private final QcSvc quality;

    public MakeSvc(Db db, SupportSvc support, StockSvc stock, QcSvc quality) {
        this.db = db;
        this.support = support;
        this.stock = stock;
        this.quality = quality;
    }

    @Transactional
    public Map<String, Object> create(Map<String, Object> body) {
        Auth.require("PRODUCER", "SALES");
        String product = Vals.req(body, "productCode", "产品");
        support.mustMaterial(product);
        BigDecimal qty = Vals.qty(body.get("qty"), "数量");
        LocalDate start = Vals.dateOpt(body.get("startDate"), "开工日期");
        LocalDate end = Vals.dateOpt(body.get("endDate"), "完工日期");
        if (start != null && end != null && start.isAfter(end)) {
            throw BizException.of(10001, "开工日期不得晚于完工日期");
        }
        String sourceType = Vals.str(body, "sourceType");
        String sourceBill = Vals.str(body, "sourceBill");
        if (sourceType == null) {
            sourceType = sourceBill == null ? "MANUAL" : "SO";
        }
        BigDecimal over = body.get("overReportRate") == null ? support.overReportDefault() : Vals.num(body.get("overReportRate"), "允许超报比例", 4, true);
        List<Map<String, Object>> ops = body.get("ops") instanceof List<?> ? Vals.items(Map.of("items", body.get("ops"))) : List.of();
        if (ops.isEmpty()) {
            ops = List.of(Map.of("opNo", "10", "opName", "加工"));
        }
        String billNo = support.nextNo("SC");
        CurrentUser user = Auth.get();
        db.update("""
                INSERT INTO pr_order(id, bill_no, product_code, qty, start_date, end_date, source_type, source_bill, status, finished_qty, inbound_qty, over_report_rate, remark, dept_code, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,?,?,?,'DRAFT',0,0,?,?,?,?,?,1,FALSE)
                """, Ids.next(), billNo, product, qty,
                start == null ? null : java.sql.Date.valueOf(start), end == null ? null : java.sql.Date.valueOf(end),
                sourceType, sourceBill, over, Vals.str(body, "remark"), user.dept, user.account, support.ts());
        for (Map<String, Object> op : ops) {
            String opNo = Vals.req(op, "opNo", "工序号");
            String opName = Vals.req(op, "opName", "工序名称");
            BigDecimal plan = op.get("planQty") == null ? qty : Vals.qty(op.get("planQty"), "计划数量");
            db.update("""
                    INSERT INTO pr_order_op(id, bill_no, op_no, op_name, plan_qty, good_qty, bad_qty)
                    VALUES (?,?,?,?,?,0,0)
                    """, Ids.next(), billNo, opNo, opName, plan);
        }
        support.log("生产", "新增", billNo, sourceBill, qty.toPlainString());
        return Map.of("orderNo", billNo, "status", "DRAFT");
    }

    @Transactional
    public String fromSales(String soNo) {
        Auth.require("SALES", "PRODUCER");
        Map<String, Object> so = db.one("SELECT * FROM sd_order WHERE bill_no=? AND deleted=FALSE", soNo);
        if (so == null || !"AUDITED".equals(so.get("status"))) {
            throw BizException.of(30003, "只有已审核的销售订单可以下达生产");
        }
        List<Map<String, Object>> lines = db.list("SELECT * FROM sd_order_d WHERE bill_no=?", soNo);
        if (lines.size() != 1) {
            throw BizException.of(10001, "下达生产目前按单产品订单处理，请拆成一行产品");
        }
        Map<String, Object> line = lines.get(0);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("productCode", line.get("materialCode"));
        body.put("qty", Vals.dec(line.get("qty")).toPlainString());
        body.put("sourceType", "SO");
        body.put("sourceBill", soNo);
        body.put("startDate", String.valueOf(so.get("orderDate")));
        body.put("endDate", String.valueOf(so.get("deliveryDate")));
        body.put("ops", List.of(Map.of("opNo", "10", "opName", "装配"), Map.of("opNo", "20", "opName", "检验")));
        return String.valueOf(create(body).get("orderNo"));
    }

    @Transactional
    public void submit(String billNo) {
        Auth.require("PRODUCER");
        Map<String, Object> order = must(billNo);
        support.requireState(String.valueOf(order.get("status")), "SUBMIT");
        lockComponents(order);
        db.update("UPDATE pr_order SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
        support.openFlow("MO", billNo, "待审核生产订单 " + billNo);
        support.log("生产", "下达提交", billNo, "DRAFT", "SUBMITTED");
    }

    @Transactional
    public void withdraw(String billNo) {
        Map<String, Object> order = must(billNo);
        support.requireState(String.valueOf(order.get("status")), "WITHDRAW");
        Integer reports = db.jdbc().queryForObject("SELECT COUNT(1) FROM pr_work_report WHERE order_no=? AND status='SUBMITTED'", Integer.class, billNo);
        if (reports != null && reports > 0) {
            throw BizException.of(30003, "已有报工记录，不能撤回");
        }
        stock.releaseBillLocks(billNo);
        db.update("UPDATE pr_order SET status='DRAFT', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos("MO", billNo);
    }

    @Transactional
    public void audit(String billNo) {
        Map<String, Object> order = must(billNo);
        support.requireState(String.valueOf(order.get("status")), "AUDIT");
        support.passNode("MO", billNo);
        db.update("UPDATE pr_order SET status='AUDITED', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos("MO", billNo);
        support.tell(String.valueOf(order.get("createdBy")), "生产订单已下达", billNo);
    }

    @Transactional
    public void unaudit(String billNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "反审核原因不能为空");
        }
        must(billNo);
        Integer n = db.jdbc().queryForObject("""
                SELECT COUNT(1) FROM wm_bill WHERE source_bill=? AND bill_type IN ('MI','PI') AND status<>'VOIDED' AND deleted=FALSE
                """, Integer.class, billNo);
        if (n != null && n > 0) {
            throw BizException.of(30003, "已有发料或入库，不能反审核");
        }
        Integer reports = db.jdbc().queryForObject("SELECT COUNT(1) FROM pr_work_report WHERE order_no=? AND status='SUBMITTED'", Integer.class, billNo);
        if (reports != null && reports > 0) {
            throw BizException.of(30003, "已有报工记录，不能反审核");
        }
        db.update("UPDATE pr_order SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
        support.log("生产", "反审核", billNo, "AUDITED", reason);
    }

    @Transactional
    public void close(String billNo) {
        Map<String, Object> order = must(billNo);
        Map<String, Object> last = db.one("SELECT * FROM pr_order_op WHERE bill_no=? ORDER BY op_no DESC LIMIT 1", billNo);
        if (last == null || Vals.dec(last.get("goodQty")).compareTo(Vals.dec(last.get("planQty"))) < 0) {
            throw BizException.of(30003, "末道工序未完成，不能关闭");
        }
        if (Vals.dec(order.get("inboundQty")).compareTo(Vals.dec(order.get("finishedQty"))) < 0) {
            throw BizException.of(30003, "入库未完成，不能关闭");
        }
        stock.releaseBillLocks(billNo);
        db.update("UPDATE pr_order SET status='CLOSED', version=version+1 WHERE bill_no=?", billNo);
    }

    @Transactional
    public String issue(String billNo, Map<String, Object> body) {
        Auth.require("PRODUCER");
        Map<String, Object> order = must(billNo);
        if (!"AUDITED".equals(order.get("status"))) {
            throw BizException.of(30003, "生产订单未下达，不能发料");
        }
        String auth = Vals.str(body, "authReason");
        List<StockSvc.Line> lines = new ArrayList<>();
        List<Map<String, Object>> bom = db.list("""
                SELECT i.* FROM md_bom_item i JOIN md_bom b ON b.id=i.bom_id
                WHERE b.parent_code=? AND b.status='ENABLED'
                """, order.get("productCode"));
        Map<String, BigDecimal> need = new LinkedHashMap<>();
        if (bom.isEmpty()) {
            if (!(body.get("items") instanceof List<?>)) {
                throw BizException.of(10001, "物料清单缺失，请手工增加发料行");
            }
        }
        for (Map<String, Object> item : bom) {
            BigDecimal qty = Vals.dec(order.get("qty")).multiply(Vals.dec(item.get("stdQty"))).multiply(BigDecimal.ONE.add(Vals.dec(item.get("lossRate")))).setScale(4, RoundingMode.HALF_UP);
            need.put(String.valueOf(item.get("childCode")), qty);
        }
        Map<String, BigDecimal> issued = issuedQty(billNo);
        if (body.get("items") instanceof List<?>) {
            for (Map<String, Object> item : Vals.items(body)) {
                String material = Vals.req(item, "materialCode", "物料");
                BigDecimal qty = Vals.qty(item.get("qty"), "发料数量");
                boolean manual = !need.containsKey(material);
                BigDecimal base = need.getOrDefault(material, BigDecimal.ZERO);
                BigDecimal already = issued.getOrDefault(material, BigDecimal.ZERO);
                if (already.add(qty).compareTo(base) > 0) {
                    if (auth == null) {
                        throw BizException.of(30001, "物料 " + material + " 超领，标准需求 " + base.toPlainString() + "，已发 " + already.toPlainString());
                    }
                    Auth.requireOverride(auth);
                }
                Map<String, Object> mat = support.mustMaterial(material);
                String batch = Vals.str(item, "batchNo");
                lines.add(new StockSvc.Line(material, batch == null ? pickBatch(billNo, material, String.valueOf(mat.get("defaultWh"))) : batch, null, qty, BigDecimal.ZERO.setScale(6, RoundingMode.UNNECESSARY), manual, null));
            }
        } else {
            for (Map.Entry<String, BigDecimal> e : need.entrySet()) {
                BigDecimal already = issued.getOrDefault(e.getKey(), BigDecimal.ZERO);
                BigDecimal qty = e.getValue().subtract(already);
                if (qty.signum() <= 0) {
                    continue;
                }
                Map<String, Object> mat = support.mustMaterial(e.getKey());
                lines.add(new StockSvc.Line(e.getKey(), pickBatch(billNo, e.getKey(), String.valueOf(mat.get("defaultWh"))), null, qty, BigDecimal.ZERO.setScale(6, RoundingMode.UNNECESSARY), false, null));
            }
        }
        if (lines.isEmpty()) {
            throw BizException.of(10001, "没有需要发料的数量");
        }
        String wh = String.valueOf(support.mustMaterial(lines.get(0).material()).get("defaultWh"));
        return stock.createBill("MI", wh, null, null, null, billNo, "MO", "生产发料", lines);
    }

    @Transactional
    public String inbound(String billNo, Map<String, Object> body) {
        Auth.require("PRODUCER");
        Map<String, Object> order = must(billNo);
        if (!"AUDITED".equals(order.get("status"))) {
            throw BizException.of(30003, "生产订单未下达，不能入库");
        }
        Integer reports = db.jdbc().queryForObject("SELECT COUNT(1) FROM pr_work_report WHERE order_no=? AND status='SUBMITTED'", Integer.class, billNo);
        if (reports == null || reports == 0) {
            throw BizException.of(30012, "未产生报工记录的订单不得入库");
        }
        BigDecimal qty = Vals.qty(body.get("qty"), "入库数量");
        BigDecimal remain = Vals.dec(order.get("finishedQty")).subtract(Vals.dec(order.get("inboundQty")));
        if (qty.compareTo(remain) > 0) {
            throw BizException.of(30012, "入库数量不得超过报工累计合格数，当前还可入库 " + remain.setScale(4, RoundingMode.HALF_UP).toPlainString());
        }
        Map<String, Object> mat = support.mustMaterial(String.valueOf(order.get("productCode")));
        String batch = Vals.str(body, "batchNo");
        if (SupportSvc.flag(mat.get("batchFlag")) && batch == null) {
            throw BizException.of(10001, "产成品必须填写批号");
        }
        List<StockSvc.Line> lines = new ArrayList<>();
        if (SupportSvc.flag(mat.get("serialFlag"))) {
            @SuppressWarnings("unchecked")
            List<Object> serials = (List<Object>) body.get("serials");
            if (serials == null || serials.size() != qty.intValue()) {
                throw BizException.of(10001, "序列号个数必须等于入库数量");
            }
            for (Object serial : serials) {
                lines.add(new StockSvc.Line(String.valueOf(order.get("productCode")), batch, String.valueOf(serial), BigDecimal.ONE.setScale(4, RoundingMode.UNNECESSARY), BigDecimal.ZERO.setScale(6, RoundingMode.UNNECESSARY), false, null));
            }
        } else {
            lines.add(new StockSvc.Line(String.valueOf(order.get("productCode")), batch, null, qty, BigDecimal.ZERO.setScale(6, RoundingMode.UNNECESSARY), false, null));
        }
        String wh = Vals.str(body, "warehouseCode");
        if (wh == null) {
            wh = String.valueOf(mat.get("defaultWh"));
        }
        String pi = stock.createBill("PI", wh, null, null, null, billNo, "MO", "生产入库", lines);
        if (SupportSvc.flag(mat.get("inspectFlag"))) {
            quality.createLinked("PQ", billNo, String.valueOf(order.get("productCode")), batch, qty);
        }
        return pi;
    }

    @Transactional
    public Map<String, Object> report(Map<String, Object> body) {
        Auth.require("REPORTER", "TEAM_LEAD", "PRODUCER");
        String orderNo = Vals.req(body, "productionOrderNo", "生产订单");
        String opNo = Vals.req(body, "opNo", "工序号");
        Map<String, Object> order = must(orderNo);
        if (!"AUDITED".equals(order.get("status")) && !"SUBMITTED".equals(order.get("status"))) {
            throw BizException.of(30003, "生产订单未下达，不能报工");
        }
        if ("SUBMITTED".equals(order.get("status"))) {
            throw BizException.of(30003, "生产订单尚未审核，不能报工");
        }
        Map<String, Object> op = db.one("SELECT * FROM pr_order_op WHERE bill_no=? AND op_no=?", orderNo, opNo);
        if (op == null) {
            throw BizException.of(30011, "工序 " + opNo + " 不存在或不属于订单 " + orderNo);
        }
        BigDecimal good = Vals.qtyAllowZero(body.get("goodQty"), "合格数量");
        BigDecimal bad = Vals.qtyAllowZero(body.get("badQty"), "不合格数量");
        if (good.signum() == 0 && bad.signum() == 0) {
            throw BizException.of(10001, "合格数量与不合格数量不能同时为 0");
        }
        if (body.get("items") instanceof List<?> list && !list.isEmpty()) {
            BigDecimal sg = BigDecimal.ZERO;
            BigDecimal sb = BigDecimal.ZERO;
            for (Object o : list) {
                Map<?, ?> row = (Map<?, ?>) o;
                sg = sg.add(Vals.qtyAllowZero(row.get("goodQty"), "合格数量"));
                sb = sb.add(Vals.qtyAllowZero(row.get("badQty"), "不合格数量"));
            }
            if (sg.compareTo(good) != 0 || sb.compareTo(bad) != 0) {
                throw BizException.of(10001, "批量报工明细合计必须等于表头合格数与不合格数");
            }
        }
        Map<String, Object> prev = db.one("SELECT good_qty FROM pr_order_op WHERE bill_no=? AND op_no<? ORDER BY op_no DESC LIMIT 1", orderNo, opNo);
        if (prev != null && Vals.dec(op.get("goodQty")).add(Vals.dec(op.get("badQty"))).add(good).add(bad).compareTo(Vals.dec(prev.get("goodQty"))) > 0) {
            throw BizException.of(30011, "上道工序尚未完成，本工序可报数量不能超过上道合格数");
        }
        BigDecimal cap = Vals.dec(op.get("planQty")).multiply(BigDecimal.ONE.add(Vals.dec(order.get("overReportRate")))).setScale(4, RoundingMode.HALF_UP);
        BigDecimal accumulated = Vals.dec(op.get("goodQty"));
        if (accumulated.add(good).compareTo(cap) > 0) {
            BigDecimal remain = cap.subtract(accumulated).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            throw BizException.of(30005, "超量报工，剩余可报数量 " + remain.toPlainString());
        }
        String mode = Vals.req(body, "reportMode", "报工方式");
        String source = Vals.req(body, "source", "数据来源");
        if (!List.of("SCAN", "MANUAL").contains(mode) || !List.of("SITE", "SUPPLEMENT").contains(source)) {
            throw BizException.of(10001, "报工方式或来源不正确");
        }
        BigDecimal hours = Vals.num(body.get("workHours"), "工时", 2, false);
        CurrentUser user = Auth.get();
        String worker = Vals.str(body, "workerCode");
        if (worker == null) {
            worker = user.account;
        }
        String reportNo = support.nextNo("BG");
        db.update("""
                INSERT INTO pr_work_report(id, report_no, order_no, op_no, good_qty, bad_qty, work_hours, worker_code, team_code, report_mode, source_type, status, audit_status, remark, created_by, created_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,'SUBMITTED','PENDING',?,?,?)
                """, Ids.next(), reportNo, orderNo, opNo, good, bad, hours, worker, user.team == null ? Vals.str(body, "teamCode") : user.team,
                mode, source, Vals.str(body, "remark"), user.account, support.ts());
        if (body.get("items") instanceof List<?> list) {
            int n = 1;
            for (Object o : list) {
                Map<?, ?> row = (Map<?, ?>) o;
                db.update("INSERT INTO pr_work_report_d(id, report_no, line_no, good_qty, bad_qty, serial_no) VALUES (?,?,?,?,?,?)",
                        Ids.next(), reportNo, n++, Vals.qtyAllowZero(row.get("goodQty"), "合格数量"), Vals.qtyAllowZero(row.get("badQty"), "不合格数量"), row.get("serialNo"));
            }
        }
        db.update("UPDATE pr_order_op SET good_qty=good_qty+?, bad_qty=bad_qty+? WHERE bill_no=? AND op_no=?", good, bad, orderNo, opNo);
        refreshFinished(orderNo);
        Map<String, Object> now = db.one("SELECT good_qty, plan_qty FROM pr_order_op WHERE bill_no=? AND op_no=?", orderNo, opNo);
        BigDecimal progress = Vals.dec(now.get("planQty")).signum() == 0 ? BigDecimal.ZERO
                : Vals.dec(now.get("goodQty")).divide(Vals.dec(now.get("planQty")), 4, RoundingMode.HALF_UP);
        support.log("报工", "提交", reportNo, orderNo, good.toPlainString());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reportNo", reportNo);
        data.put("opNo", opNo);
        data.put("accumulatedGoodQty", Vals.dec(now.get("goodQty")).setScale(4, RoundingMode.HALF_UP));
        data.put("progress", progress);
        return data;
    }

    @Transactional
    public void withdrawReport(String reportNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "撤回原因不能为空");
        }
        Map<String, Object> report = db.one("SELECT * FROM pr_work_report WHERE report_no=?", reportNo);
        if (report == null || !"SUBMITTED".equals(report.get("status"))) {
            throw BizException.of(30003, "报工记录不存在或已撤回");
        }
        CurrentUser user = Auth.get();
        if (!user.admin() && !user.account.equals(report.get("workerCode")) && !user.account.equals(report.get("createdBy")) && !user.has("TEAM_LEAD") && !user.has("PRODUCER")) {
            throw BizException.of(20003, "只能撤回本人或本班组的报工");
        }
        String orderNo = String.valueOf(report.get("orderNo"));
        db.update("UPDATE pr_order_op SET good_qty=good_qty-?, bad_qty=bad_qty-? WHERE bill_no=? AND op_no=? AND good_qty>=? AND bad_qty>=?",
                Vals.dec(report.get("goodQty")), Vals.dec(report.get("badQty")), orderNo, report.get("opNo"), Vals.dec(report.get("goodQty")), Vals.dec(report.get("badQty")));
        refreshFinished(orderNo);
        Map<String, Object> order = must(orderNo);
        if (Vals.dec(order.get("inboundQty")).compareTo(Vals.dec(order.get("finishedQty"))) > 0) {
            throw BizException.of(30003, "撤回后累计合格数将小于已入库数量");
        }
        db.update("UPDATE pr_work_report SET status='WITHDRAWN', withdraw_reason=? WHERE report_no=?", reason, reportNo);
        support.log("报工", "撤回", reportNo, "SUBMITTED", reason);
    }

    private void refreshFinished(String orderNo) {
        Map<String, Object> last = db.one("SELECT good_qty FROM pr_order_op WHERE bill_no=? ORDER BY op_no DESC LIMIT 1", orderNo);
        BigDecimal finished = last == null ? BigDecimal.ZERO : Vals.dec(last.get("goodQty"));
        db.update("UPDATE pr_order SET finished_qty=? WHERE bill_no=?", finished, orderNo);
    }

    private void lockComponents(Map<String, Object> order) {
        List<Map<String, Object>> bom = db.list("""
                SELECT i.* FROM md_bom_item i JOIN md_bom b ON b.id=i.bom_id
                WHERE b.parent_code=? AND b.status='ENABLED'
                """, order.get("productCode"));
        int line = 1;
        for (Map<String, Object> item : bom) {
            BigDecimal qty = Vals.dec(order.get("qty")).multiply(Vals.dec(item.get("stdQty"))).multiply(BigDecimal.ONE.add(Vals.dec(item.get("lossRate")))).setScale(4, RoundingMode.HALF_UP);
            Map<String, Object> mat = support.mustMaterial(String.valueOf(item.get("childCode")));
            stock.lock(String.valueOf(order.get("billNo")), line++, String.valueOf(item.get("childCode")), String.valueOf(mat.get("defaultWh")), qty);
        }
    }

    private Map<String, BigDecimal> issuedQty(String orderNo) {
        List<Map<String, Object>> rows = db.list("""
                SELECT d.material_code, COALESCE(SUM(d.qty),0) qty
                FROM wm_bill_d d JOIN wm_bill b ON b.bill_no=d.bill_no
                WHERE b.source_bill=? AND b.bill_type='MI' AND b.status<>'VOIDED' AND b.deleted=FALSE
                GROUP BY d.material_code
                """, orderNo);
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            map.put(String.valueOf(row.get("materialCode")), Vals.dec(row.get("qty")));
        }
        return map;
    }

    private String pickBatch(String orderNo, String material, String warehouse) {
        Map<String, Object> row = db.one("""
                SELECT batch_no FROM wm_lock WHERE source_bill=? AND material_code=? AND warehouse_code=? AND status='LOCKED' ORDER BY batch_no LIMIT 1
                """, orderNo, material, warehouse);
        if (row != null) {
            return String.valueOf(row.get("batchNo"));
        }
        Map<String, Object> bal = db.one("SELECT batch_no FROM wm_balance WHERE material_code=? AND warehouse_code=? AND on_hand>locked_qty ORDER BY batch_no LIMIT 1", material, warehouse);
        return bal == null ? "-" : String.valueOf(bal.get("batchNo"));
    }

    public Map<String, Object> must(String billNo) {
        Map<String, Object> order = db.one("SELECT * FROM pr_order WHERE bill_no=? AND deleted=FALSE", billNo);
        if (order == null) {
            throw BizException.of(10001, "生产订单不存在：" + billNo);
        }
        return order;
    }

    public Map<String, Object> detail(String billNo) {
        Map<String, Object> order = must(billNo);
        List<Map<String, Object>> ops = db.list("SELECT * FROM pr_order_op WHERE bill_no=? ORDER BY op_no", billNo);
        for (Map<String, Object> op : ops) {
            BigDecimal plan = Vals.dec(op.get("planQty"));
            BigDecimal good = Vals.dec(op.get("goodQty"));
            String st = good.signum() == 0 ? "未开始" : good.compareTo(plan) >= 0 ? "已完成" : "进行中";
            op.put("opStatus", st);
        }
        order.put("ops", ops);
        order.put("finishedQty", Vals.dec(order.get("finishedQty")).setScale(4, RoundingMode.HALF_UP));
        return order;
    }
}
