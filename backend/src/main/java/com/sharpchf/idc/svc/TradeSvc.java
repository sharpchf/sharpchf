package com.sharpchf.idc.svc;

import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import org.springframework.context.annotation.Lazy;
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
public class TradeSvc {
    private final Db db;
    private final SupportSvc support;
    private final StockSvc stock;
    private final QcSvc quality;

    public TradeSvc(Db db, SupportSvc support, StockSvc stock, @Lazy QcSvc quality) {
        this.db = db;
        this.support = support;
        this.stock = stock;
        this.quality = quality;
    }

    @Transactional
    public Map<String, Object> createPo(Map<String, Object> body) {
        Auth.require("PURCHASER");
        String supplier = Vals.req(body, "supplierCode", "供应商");
        support.mustSupplier(supplier);
        LocalDate orderDate = Vals.date(body.get("orderDate"), "下单日期");
        LocalDate delivery = Vals.date(body.get("deliveryDate"), "交货期");
        if (orderDate.isAfter(delivery)) {
            throw BizException.of(10001, "下单日期不得晚于交货期");
        }
        BigDecimal taxRate = body.get("taxRate") == null ? support.taxRate() : Vals.num(body.get("taxRate"), "税率", 4, true);
        List<Map<String, Object>> items = Vals.items(body);
        String auth = Vals.str(body, "authReason");
        BigDecimal amount = BigDecimal.ZERO;
        List<BigDecimal[]> priced = new ArrayList<>();
        for (Map<String, Object> item : items) {
            String material = Vals.req(item, "materialCode", "物料");
            support.mustMaterial(material);
            BigDecimal qty = Vals.qty(item.get("qty"), "数量");
            BigDecimal price = Vals.price(item.get("price"), "单价");
            Map<String, Object> agree = db.one("""
                    SELECT agree_price FROM md_price WHERE status='ENABLED' AND target_type='SUPPLIER' AND target_code=? AND material_code=?
                      AND (valid_from IS NULL OR valid_from<=?) AND (valid_to IS NULL OR valid_to>=?)
                    ORDER BY id DESC LIMIT 1
                    """, supplier, material, java.sql.Date.valueOf(orderDate), java.sql.Date.valueOf(orderDate));
            if (agree != null && agree.get("agreePrice") != null && price.compareTo(Vals.dec(agree.get("agreePrice"))) > 0) {
                if (auth == null) {
                    throw BizException.of(30004, "物料 " + material + " 单价 " + price.toPlainString() + " 高于协议价 " + Vals.dec(agree.get("agreePrice")).toPlainString() + "，须授权后保存");
                }
                Auth.requireOverride(auth);
            }
            BigDecimal taxPrice = Vals.taxPrice(price, taxRate);
            BigDecimal taxAmount = Vals.money(qty, taxPrice);
            amount = amount.add(taxAmount);
            priced.add(new BigDecimal[]{qty, price, taxPrice, taxAmount});
        }
        Vals.remark(Vals.str(body, "remark"));
        String billNo = support.nextNo("CG");
        var user = Auth.get();
        db.update("""
                INSERT INTO pu_order(id, bill_no, supplier_code, order_date, delivery_date, status, amount, tax_rate, remark, dept_code, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,'DRAFT',?,?,?,?,?,?,1,FALSE)
                """, Ids.next(), billNo, supplier, java.sql.Date.valueOf(orderDate), java.sql.Date.valueOf(delivery), amount, taxRate,
                Vals.str(body, "remark"), user.dept, user.account, support.ts());
        int line = 1;
        int i = 0;
        for (Map<String, Object> item : items) {
            BigDecimal[] p = priced.get(i++);
            db.update("""
                    INSERT INTO pu_order_d(id, bill_no, line_no, material_code, qty, price, tax_price, tax_amount, arrived_qty)
                    VALUES (?,?,?,?,?,?,?,?,0)
                    """, Ids.next(), billNo, line++, item.get("materialCode"), p[0], p[1], p[2], p[3]);
        }
        support.log("采购", "新增", billNo, null, amount.toPlainString());
        return Map.of("orderNo", billNo, "status", "DRAFT", "amount", amount);
    }

    @Transactional
    public void submitPo(String billNo) {
        Auth.require("PURCHASER");
        Map<String, Object> bill = mustPo(billNo);
        support.requireState(String.valueOf(bill.get("status")), "SUBMIT");
        db.update("UPDATE pu_order SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
        support.openFlow("PO", billNo, "待审核采购订单 " + billNo);
        support.log("采购", "提交", billNo, "DRAFT", "SUBMITTED");
    }

    @Transactional
    public void auditPo(String billNo) {
        Map<String, Object> bill = mustPo(billNo);
        support.requireState(String.valueOf(bill.get("status")), "AUDIT");
        support.passNode("PO", billNo);
        db.update("UPDATE pu_order SET status='AUDITED', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos("PO", billNo);
        support.tell(String.valueOf(bill.get("createdBy")), "采购订单已审核", billNo);
        support.log("采购", "审核", billNo, "SUBMITTED", "AUDITED");
    }

    @Transactional
    public void withdrawPo(String billNo) {
        Map<String, Object> bill = mustPo(billNo);
        support.requireState(String.valueOf(bill.get("status")), "WITHDRAW");
        db.update("UPDATE pu_order SET status='DRAFT', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos("PO", billNo);
    }

    @Transactional
    public void unauditPo(String billNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "反审核原因不能为空");
        }
        mustPo(billNo);
        Integer n = db.jdbc().queryForObject("SELECT COUNT(1) FROM pu_arrival WHERE po_no=? AND status<>'VOIDED'", Integer.class, billNo);
        if (n != null && n > 0) {
            throw BizException.of(30003, "已有到货记录，不能反审核");
        }
        db.update("UPDATE pu_order SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
        support.log("采购", "反审核", billNo, "AUDITED", reason);
    }

    @Transactional
    public void closePo(String billNo) {
        mustPo(billNo);
        Integer n = db.jdbc().queryForObject("SELECT COUNT(1) FROM pu_arrival WHERE po_no=? AND status='PENDING'", Integer.class, billNo);
        if (n != null && n > 0) {
            throw BizException.of(30003, "到货记录未执行完毕，订单不得关闭");
        }
        db.update("UPDATE pu_order SET status='CLOSED', version=version+1 WHERE bill_no=?", billNo);
        support.log("采购", "关闭", billNo, "AUDITED", "CLOSED");
    }

    @Transactional
    public void voidPo(String billNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "作废原因不能为空");
        }
        Map<String, Object> bill = mustPo(billNo);
        if ("AUDITED".equals(bill.get("status"))) {
            unauditPo(billNo, reason);
        }
        db.update("UPDATE pu_order SET status='VOIDED', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos("PO", billNo);
    }

    @Transactional
    public void deletePo(String billNo) {
        Map<String, Object> bill = mustPo(billNo);
        if (!"DRAFT".equals(bill.get("status"))) {
            throw BizException.of(30003, "仅草稿可以删除");
        }
        db.update("DELETE FROM pu_order_d WHERE bill_no=?", billNo);
        db.update("DELETE FROM pu_order WHERE bill_no=?", billNo);
    }

    @Transactional
    public Map<String, Object> arrive(Map<String, Object> body) {
        Auth.require("PURCHASER");
        String poNo = Vals.req(body, "poNo", "采购订单");
        Map<String, Object> po = mustPo(poNo);
        if (!"AUDITED".equals(po.get("status"))) {
            throw BizException.of(30003, "只有已审核的采购订单可以到货");
        }
        List<Map<String, Object>> items = Vals.items(body);
        List<StockSvc.Line> lines = new ArrayList<>();
        List<String[]> arrivals = new ArrayList<>();
        for (Map<String, Object> item : items) {
            int lineNo = Vals.integer(item.get("lineNo"));
            Map<String, Object> line = db.one("SELECT * FROM pu_order_d WHERE bill_no=? AND line_no=?", poNo, lineNo);
            if (line == null) {
                throw BizException.of(10001, "订单行不存在：" + lineNo);
            }
            BigDecimal qty = Vals.qty(item.get("qty"), "到货数量");
            Map<String, Object> mat = support.mustMaterial(String.valueOf(line.get("materialCode")));
            BigDecimal rate = Vals.dec(mat.get("overReceiveRate"));
            BigDecimal cap = Vals.dec(line.get("qty")).multiply(BigDecimal.ONE.add(rate)).setScale(4, RoundingMode.HALF_UP);
            BigDecimal arrived = Vals.dec(line.get("arrivedQty"));
            if (arrived.add(qty).compareTo(cap) > 0) {
                throw BizException.of(30001, "物料 " + line.get("materialCode") + " 累计到货不得超过 " + cap.toPlainString() + "，已到货 " + arrived.toPlainString());
            }
            String batch = Vals.str(item, "batchNo");
            if (SupportSvc.flag(mat.get("batchFlag")) && batch == null) {
                throw BizException.of(10001, "物料 " + line.get("materialCode") + " 必须填写批号");
            }
            db.update("UPDATE pu_order_d SET arrived_qty=arrived_qty+? WHERE id=?", qty, Long.valueOf(String.valueOf(line.get("id"))));
            lines.add(new StockSvc.Line(String.valueOf(line.get("materialCode")), batch, null, qty, Vals.dec(line.get("taxPrice")), false, null));
            arrivals.add(new String[]{String.valueOf(lineNo), String.valueOf(line.get("materialCode")), qty.toPlainString(), batch == null ? "" : batch, String.valueOf(SupportSvc.flag(mat.get("inspectFlag")))});
        }
        String wh = Vals.str(body, "warehouseCode");
        if (wh == null) {
            wh = String.valueOf(support.mustMaterial(lines.get(0).material()).get("defaultWh"));
        }
        String inbound = stock.createBill("WI", wh, null, String.valueOf(po.get("supplierCode")), "SUPPLIER", poNo, "PO", "到货生成", lines);
        int idx = 1;
        for (String[] a : arrivals) {
            String arrivalNo = support.nextNo("DH");
            String inspection = null;
            if ("true".equals(a[4])) {
                inspection = quality.createLinked("IQ", inbound, a[1], a[3], new BigDecimal(a[2]));
            }
            db.update("""
                    INSERT INTO pu_arrival(id, arrival_no, po_no, line_no, material_code, qty, batch_no, need_inspect, inbound_bill_no, inspection_no, status, created_by, created_at)
                    VALUES (?,?,?,?,?,?,?,?,?,?,'PENDING',?,?)
                    """, Ids.next(), arrivalNo, poNo, Integer.parseInt(a[0]), a[1], new BigDecimal(a[2]), a[3].isEmpty() ? null : a[3],
                    "true".equals(a[4]), inbound, inspection, Auth.get().account, support.ts());
            idx++;
        }
        support.log("采购", "到货", poNo, null, inbound);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("poNo", poNo);
        data.put("inboundBillNo", inbound);
        data.put("status", "PENDING");
        return data;
    }

    @Transactional
    public Map<String, Object> createSo(Map<String, Object> body) {
        Auth.require("SALES");
        String customer = Vals.req(body, "customerCode", "客户");
        Map<String, Object> cust = support.mustCustomer(customer);
        LocalDate orderDate = Vals.date(body.get("orderDate"), "下单日期");
        LocalDate delivery = Vals.date(body.get("deliveryDate"), "交货期");
        if (orderDate.isAfter(delivery)) {
            throw BizException.of(10001, "下单日期不得晚于交货期");
        }
        BigDecimal taxRate = body.get("taxRate") == null ? support.taxRate() : Vals.num(body.get("taxRate"), "税率", 4, true);
        String auth = Vals.str(body, "authReason");
        List<Map<String, Object>> items = Vals.items(body);
        BigDecimal amount = BigDecimal.ZERO;
        List<BigDecimal[]> priced = new ArrayList<>();
        for (Map<String, Object> item : items) {
            String material = Vals.req(item, "materialCode", "物料");
            support.mustMaterial(material);
            BigDecimal qty = Vals.qty(item.get("qty"), "数量");
            BigDecimal price = Vals.price(item.get("price"), "单价");
            BigDecimal floor = floorPrice(customer, material, orderDate);
            if (floor != null && price.compareTo(floor) < 0) {
                if (auth == null) {
                    throw BizException.of(30004, "物料 " + material + " 单价 " + price.toPlainString() + " 低于价格下限 " + floor.toPlainString());
                }
                Auth.requireOverride(auth);
            }
            BigDecimal taxPrice = Vals.taxPrice(price, taxRate);
            BigDecimal taxAmount = Vals.money(qty, taxPrice);
            amount = amount.add(taxAmount);
            priced.add(new BigDecimal[]{qty, price, taxPrice, taxAmount});
        }
        BigDecimal credit = Vals.dec(cust.get("creditLimit"));
        BigDecimal open = openAr(customer);
        if (open.add(amount).compareTo(credit) > 0) {
            BigDecimal avail = credit.subtract(open).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            if (auth == null) {
                throw BizException.of(30013, "超出客户信用额度，可用额度 " + avail.toPlainString());
            }
            Auth.requireOverride(auth);
        }
        Vals.remark(Vals.str(body, "remark"));
        String billNo = support.nextNo("XS");
        var user = Auth.get();
        db.update("""
                INSERT INTO sd_order(id, bill_no, customer_code, order_date, delivery_date, price_policy, status, amount, tax_rate, remark, dept_code, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,?,'DRAFT',?,?,?,?,?,?,1,FALSE)
                """, Ids.next(), billNo, customer, java.sql.Date.valueOf(orderDate), java.sql.Date.valueOf(delivery), cust.get("pricePolicy"),
                amount, taxRate, Vals.str(body, "remark"), user.dept, user.account, support.ts());
        int line = 1;
        int i = 0;
        for (Map<String, Object> item : items) {
            BigDecimal[] p = priced.get(i++);
            db.update("""
                    INSERT INTO sd_order_d(id, bill_no, line_no, material_code, qty, price, tax_price, tax_amount, shipped_qty, returned_qty)
                    VALUES (?,?,?,?,?,?,?,?,0,0)
                    """, Ids.next(), billNo, line++, item.get("materialCode"), p[0], p[1], p[2], p[3]);
        }
        support.log("销售", "新增", billNo, null, amount.toPlainString());
        return Map.of("orderNo", billNo, "status", "DRAFT", "amount", amount);
    }

    @Transactional
    public void submitSo(String billNo) {
        Auth.require("SALES");
        Map<String, Object> bill = mustSo(billNo);
        support.requireState(String.valueOf(bill.get("status")), "SUBMIT");
        for (Map<String, Object> line : db.list("SELECT * FROM sd_order_d WHERE bill_no=? ORDER BY line_no", billNo)) {
            Map<String, Object> mat = support.mustMaterial(String.valueOf(line.get("materialCode")));
            String wh = String.valueOf(mat.get("defaultWh"));
            stock.lock(billNo, Vals.integer(line.get("lineNo")), String.valueOf(line.get("materialCode")), wh, Vals.dec(line.get("qty")));
        }
        db.update("UPDATE sd_order SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
        support.openFlow("SO", billNo, "待审核销售订单 " + billNo);
        support.log("销售", "提交", billNo, "DRAFT", "SUBMITTED");
    }

    @Transactional
    public void withdrawSo(String billNo) {
        Map<String, Object> bill = mustSo(billNo);
        support.requireState(String.valueOf(bill.get("status")), "WITHDRAW");
        stock.releaseBillLocks(billNo);
        db.update("UPDATE sd_order SET status='DRAFT', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos("SO", billNo);
    }

    @Transactional
    public void auditSo(String billNo) {
        Map<String, Object> bill = mustSo(billNo);
        support.requireState(String.valueOf(bill.get("status")), "AUDIT");
        support.passNode("SO", billNo);
        db.update("UPDATE sd_order SET status='AUDITED', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos("SO", billNo);
        support.tell(String.valueOf(bill.get("createdBy")), "销售订单已审核", billNo);
    }

    @Transactional
    public void unauditSo(String billNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "反审核原因不能为空");
        }
        mustSo(billNo);
        Integer n = db.jdbc().queryForObject("SELECT COUNT(1) FROM wm_bill WHERE source_bill=? AND bill_type='WO' AND status<>'VOIDED' AND deleted=FALSE", Integer.class, billNo);
        if (n != null && n > 0) {
            throw BizException.of(30003, "已有销售出库，不能反审核");
        }
        db.update("UPDATE sd_order SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
        support.log("销售", "反审核", billNo, "AUDITED", reason);
    }

    @Transactional
    public void closeSo(String billNo) {
        mustSo(billNo);
        Integer n = db.jdbc().queryForObject("SELECT COUNT(1) FROM wm_bill WHERE source_bill=? AND bill_type='WO' AND status IN ('DRAFT','SUBMITTED') AND deleted=FALSE", Integer.class, billNo);
        if (n != null && n > 0) {
            throw BizException.of(30003, "存在未完成的出库单，不能关闭");
        }
        stock.releaseBillLocks(billNo);
        db.update("UPDATE sd_order SET status='CLOSED', version=version+1 WHERE bill_no=?", billNo);
    }

    @Transactional
    public void voidSo(String billNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "作废原因不能为空");
        }
        Map<String, Object> bill = mustSo(billNo);
        if ("AUDITED".equals(bill.get("status"))) {
            unauditSo(billNo, reason);
        }
        stock.releaseBillLocks(billNo);
        db.update("UPDATE sd_order SET status='VOIDED', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos("SO", billNo);
    }

    @Transactional
    public void deleteSo(String billNo) {
        Map<String, Object> bill = mustSo(billNo);
        if (!"DRAFT".equals(bill.get("status"))) {
            throw BizException.of(30003, "仅草稿可以删除");
        }
        db.update("DELETE FROM sd_order_d WHERE bill_no=?", billNo);
        db.update("DELETE FROM sd_order WHERE bill_no=?", billNo);
    }

    @Transactional
    public Map<String, Object> updateSo(String billNo, Map<String, Object> body) {
        Map<String, Object> bill = mustSo(billNo);
        if (!"DRAFT".equals(bill.get("status"))) {
            throw BizException.of(30003, "已审核单据不能直接修改，请先反审核并撤回到草稿");
        }
        List<Map<String, Object>> old = db.list("SELECT line_no, qty FROM sd_order_d WHERE bill_no=?", billNo);
        db.update("DELETE FROM sd_order_d WHERE bill_no=?", billNo);
        db.update("DELETE FROM sd_order WHERE bill_no=?", billNo);
        Map<String, Object> created = createSo(body);
        String fresh = String.valueOf(created.get("orderNo"));
        List<Map<String, Object>> mos = db.list("SELECT bill_no FROM pr_order WHERE source_bill=? AND status<>'VOIDED' AND deleted=FALSE", billNo);
        if (!mos.isEmpty()) {
            support.change(billNo, "销售订单数量已调整为新单 " + fresh + "，关联生产订单 " + mos.get(0).get("billNo") + " 未自动修改");
        }
        if (!old.isEmpty()) {
            support.log("销售", "变更", billNo, String.valueOf(old), fresh);
        }
        return created;
    }

    @Transactional
    public String ship(String orderNo, Map<String, Object> body) {
        Auth.require("SALES");
        Map<String, Object> order = mustSo(orderNo);
        if (!"AUDITED".equals(order.get("status")) && !"SUBMITTED".equals(order.get("status"))) {
            throw BizException.of(30003, "订单未审核，不能出库");
        }
        if ("SUBMITTED".equals(order.get("status"))) {
            throw BizException.of(30003, "订单尚未审核，不能出库");
        }
        Map<String, Object> cust = support.mustCustomer(String.valueOf(order.get("customerCode")));
        List<Map<String, Object>> items = Vals.items(body);
        List<StockSvc.Line> lines = new ArrayList<>();
        BigDecimal amount = BigDecimal.ZERO;
        String wh = Vals.str(body, "warehouseCode");
        for (Map<String, Object> item : items) {
            int lineNo = Vals.integer(item.get("lineNo"));
            Map<String, Object> line = db.one("SELECT * FROM sd_order_d WHERE bill_no=? AND line_no=?", orderNo, lineNo);
            if (line == null) {
                throw BizException.of(10001, "订单行不存在：" + lineNo);
            }
            BigDecimal qty = Vals.qty(item.get("qty"), "出库数量");
            BigDecimal remain = Vals.dec(line.get("qty")).subtract(Vals.dec(line.get("shippedQty")));
            if (qty.compareTo(remain) > 0) {
                throw BizException.of(30001, "出库数量不得超过订单未出库数量 " + remain.setScale(4, RoundingMode.HALF_UP).toPlainString());
            }
            Map<String, Object> mat = support.mustMaterial(String.valueOf(line.get("materialCode")));
            String useWh = wh == null ? String.valueOf(mat.get("defaultWh")) : wh;
            List<Map<String, Object>> locks = db.list("""
                    SELECT * FROM wm_lock WHERE source_bill=? AND source_line=? AND status='LOCKED' ORDER BY batch_no
                    """, orderNo, lineNo);
            BigDecimal left = qty;
            if (SupportSvc.flag(mat.get("serialFlag"))) {
                List<String> serials = serials(item);
                if (serials.size() != qty.intValue()) {
                    throw BizException.of(10001, "序列号个数必须等于出库数量");
                }
                int s = 0;
                if (locks.isEmpty()) {
                    throw BizException.of(30002, "订单未锁定库存，不能出库");
                }
                for (Map<String, Object> lock : locks) {
                    if (left.signum() <= 0) {
                        break;
                    }
                    BigDecimal take = Vals.dec(lock.get("qty")).min(left);
                    int pieces = take.intValue();
                    for (int i = 0; i < pieces && s < serials.size(); i++) {
                        lines.add(new StockSvc.Line(String.valueOf(line.get("materialCode")), String.valueOf(lock.get("batchNo")), serials.get(s++), BigDecimal.ONE.setScale(4, RoundingMode.UNNECESSARY), Vals.dec(line.get("taxPrice")), false, null));
                    }
                    left = left.subtract(new BigDecimal(pieces).setScale(4, RoundingMode.UNNECESSARY));
                }
            } else if (locks.isEmpty()) {
                lines.add(new StockSvc.Line(String.valueOf(line.get("materialCode")), Vals.str(item, "batchNo"), null, qty, Vals.dec(line.get("taxPrice")), false, null));
                left = BigDecimal.ZERO;
            } else {
                for (Map<String, Object> lock : locks) {
                    if (left.signum() <= 0) {
                        break;
                    }
                    BigDecimal take = Vals.dec(lock.get("qty")).min(left).setScale(4, RoundingMode.HALF_UP);
                    lines.add(new StockSvc.Line(String.valueOf(line.get("materialCode")), String.valueOf(lock.get("batchNo")), null, take, Vals.dec(line.get("taxPrice")), false, null));
                    left = left.subtract(take);
                }
            }
            if (left.signum() > 0) {
                throw BizException.of(30002, "物料 " + line.get("materialCode") + " 锁定数量不足，还差 " + left.toPlainString());
            }
            amount = amount.add(Vals.money(qty, Vals.dec(line.get("taxPrice"))));
            wh = useWh;
        }
        BigDecimal open = openAr(String.valueOf(order.get("customerCode")));
        if (open.add(amount).compareTo(Vals.dec(cust.get("creditLimit"))) > 0) {
            String auth = Vals.str(body, "authReason");
            BigDecimal avail = Vals.dec(cust.get("creditLimit")).subtract(open).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            if (auth == null) {
                throw BizException.of(30013, "超出客户信用额度，可用额度 " + avail.toPlainString());
            }
            Auth.requireOverride(auth);
        }
        return stock.createBill("WO", wh, null, String.valueOf(order.get("customerCode")), "CUSTOMER", orderNo, "SO", "销售出库", lines);
    }

    @Transactional
    public String salesReturn(Map<String, Object> body) {
        Auth.require("SALES");
        String outbound = Vals.req(body, "sourceBill", "原出库单");
        Map<String, Object> wo = stock.mustBill(outbound);
        if (!"WO".equals(wo.get("billType")) || !"AUDITED".equals(wo.get("status"))) {
            throw BizException.of(30003, "只能对已审核的销售出库单退货");
        }
        List<Map<String, Object>> items = Vals.items(body);
        List<StockSvc.Line> lines = new ArrayList<>();
        for (Map<String, Object> item : items) {
            int lineNo = Vals.integer(item.get("lineNo"));
            Map<String, Object> src = db.one("SELECT * FROM wm_bill_d WHERE bill_no=? AND line_no=?", outbound, lineNo);
            if (src == null) {
                throw BizException.of(10001, "出库行不存在：" + lineNo);
            }
            BigDecimal qty = Vals.qty(item.get("qty"), "退货数量");
            Map<String, Object> returned = db.one("""
                    SELECT COALESCE(SUM(d.qty),0) qty FROM wm_bill_d d JOIN wm_bill b ON b.bill_no=d.bill_no
                    WHERE b.source_bill=? AND b.bill_type='RI' AND b.status<>'VOIDED' AND b.deleted=FALSE AND d.material_code=? AND d.line_no=?
                    """, outbound, src.get("materialCode"), lineNo);
            BigDecimal already = returned == null ? BigDecimal.ZERO : Vals.dec(returned.get("qty"));
            if (already.add(qty).compareTo(Vals.dec(src.get("qty"))) > 0) {
                throw BizException.of(30001, "退货数量不得超过原出库数量");
            }
            Map<String, Object> mat = support.mustMaterial(String.valueOf(src.get("materialCode")));
            String serial = Vals.str(item, "serialNo");
            if (SupportSvc.flag(mat.get("serialFlag")) && serial == null) {
                serial = Vals.str(src, "serialNo");
            }
            lines.add(new StockSvc.Line(String.valueOf(src.get("materialCode")), String.valueOf(src.get("batchNo")), serial, qty, Vals.dec(src.get("price")), false, null));
        }
        String billNo = stock.createBill("RI", String.valueOf(wo.get("warehouseCode")), null, String.valueOf(wo.get("partnerCode")), "CUSTOMER", outbound, "WO", "销售退货", lines);
        for (StockSvc.Line line : lines) {
            Map<String, Object> mat = support.mustMaterial(line.material());
            if (SupportSvc.flag(mat.get("inspectFlag"))) {
                quality.createLinked("RT", billNo, line.material(), line.batch(), line.qty());
            }
        }
        return billNo;
    }

    public Map<String, Object> mustPo(String billNo) {
        Map<String, Object> bill = db.one("SELECT * FROM pu_order WHERE bill_no=? AND deleted=FALSE", billNo);
        if (bill == null) {
            throw BizException.of(10001, "采购订单不存在：" + billNo);
        }
        support.assertOwn(String.valueOf(bill.get("createdBy")), Vals.text(bill.get("deptCode")));
        return bill;
    }

    public Map<String, Object> mustSo(String billNo) {
        Map<String, Object> bill = db.one("SELECT * FROM sd_order WHERE bill_no=? AND deleted=FALSE", billNo);
        if (bill == null) {
            throw BizException.of(10001, "销售订单不存在：" + billNo);
        }
        support.assertOwn(String.valueOf(bill.get("createdBy")), Vals.text(bill.get("deptCode")));
        return bill;
    }

    private BigDecimal floorPrice(String customer, String material, LocalDate day) {
        Map<String, Object> row = db.one("""
                SELECT floor_price FROM md_price WHERE status='ENABLED' AND material_code=? AND floor_price IS NOT NULL
                  AND ((target_type='CUSTOMER' AND target_code=?) OR target_type='STANDARD')
                  AND (valid_from IS NULL OR valid_from<=?) AND (valid_to IS NULL OR valid_to>=?)
                ORDER BY CASE WHEN target_type='CUSTOMER' THEN 0 ELSE 1 END LIMIT 1
                """, material, customer, java.sql.Date.valueOf(day), java.sql.Date.valueOf(day));
        return row == null ? null : Vals.dec(row.get("floorPrice"));
    }

    private BigDecimal openAr(String customer) {
        Map<String, Object> row = db.one("SELECT COALESCE(SUM(amount-settled_amount),0) amt FROM fi_ar_ap WHERE partner_code=? AND direction='AR' AND status='OPEN'", customer);
        return row == null ? BigDecimal.ZERO : Vals.dec(row.get("amt"));
    }

    @SuppressWarnings("unchecked")
    private List<String> serials(Map<String, Object> item) {
        Object v = item.get("serials");
        if (!(v instanceof List<?> list) || list.isEmpty()) {
            throw BizException.of(10001, "序列号物料必须传 serials");
        }
        List<String> out = new ArrayList<>();
        for (Object o : list) {
            out.add(String.valueOf(o));
        }
        return out;
    }
}
