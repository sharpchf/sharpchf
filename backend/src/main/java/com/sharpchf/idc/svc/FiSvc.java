package com.sharpchf.idc.svc;

import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class FiSvc {
    private final Db db;
    private final SupportSvc support;

    public FiSvc(Db db, SupportSvc support) {
        this.db = db;
        this.support = support;
    }

    @Transactional
    public void register(String direction, String partner, String sourceBill, BigDecimal amount, LocalDate billDate, int accountDays) {
        Map<String, Object> existing = db.one("SELECT * FROM fi_ar_ap WHERE source_bill=? AND direction=?", sourceBill, direction);
        LocalDate due = billDate.plusDays(accountDays);
        if (existing == null) {
            db.update("""
                    INSERT INTO fi_ar_ap(id, direction, partner_code, source_bill, bill_date, amount, settled_amount, due_date, status, created_at)
                    VALUES (?,?,?,?,?,?,0,?,'OPEN',?)
                    """, Ids.next(), direction, partner, sourceBill, java.sql.Date.valueOf(billDate), amount, java.sql.Date.valueOf(due), support.ts());
            return;
        }
        if (Vals.dec(existing.get("settledAmount")).signum() != 0) {
            throw BizException.of(30008, "往来记录已核销，不能重新登记");
        }
        db.update("""
                UPDATE fi_ar_ap SET partner_code=?, bill_date=?, amount=?, due_date=?, status='OPEN'
                WHERE id=?
                """, partner, java.sql.Date.valueOf(billDate), amount, java.sql.Date.valueOf(due), Long.valueOf(String.valueOf(existing.get("id"))));
    }

    @Transactional
    public void voidBySource(String sourceBill) {
        Map<String, Object> row = db.one("SELECT * FROM fi_ar_ap WHERE source_bill=? AND status='OPEN'", sourceBill);
        if (row == null) {
            return;
        }
        if (Vals.dec(row.get("settledAmount")).signum() != 0) {
            throw BizException.of(30008, "往来记录已核销，不能冲销");
        }
        db.update("UPDATE fi_ar_ap SET status='VOID' WHERE id=?", Long.valueOf(String.valueOf(row.get("id"))));
    }

    @Transactional
    public String createPayment(Map<String, Object> body) {
        Auth.requireWrite();
        Auth.require("FINANCE");
        String direction = Vals.req(body, "direction", "收付方向");
        if (!"IN".equals(direction) && !"OUT".equals(direction)) {
            throw BizException.of(10001, "方向只能是 IN 收款或 OUT 付款");
        }
        String partner = Vals.req(body, "partnerCode", "往来单位");
        if ("IN".equals(direction)) {
            support.mustCustomer(partner);
        } else {
            support.mustSupplier(partner);
        }
        BigDecimal amount = Vals.num(body.get("amount"), "金额", 2, true);
        if (amount.signum() <= 0) {
            throw BizException.of(10001, "金额必须大于 0");
        }
        LocalDate payDate = Vals.date(body.get("payDate"), "收付日期");
        String method = Vals.str(body, "settleMethod");
        Vals.remark(Vals.str(body, "remark"));
        String prefix = "IN".equals(direction) ? "SK" : "FK";
        String billNo = support.nextNo(prefix);
        var user = Auth.get();
        db.update("""
                INSERT INTO fi_payment(id, bill_no, direction, partner_code, amount, used_amount, settle_method, pay_date, status, dept_code, remark, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,0,?,?,'DRAFT',?,?,?,?,1,FALSE)
                """, Ids.next(), billNo, direction, partner, amount, method, java.sql.Date.valueOf(payDate), user.dept, Vals.str(body, "remark"), user.account, support.ts());
        support.log("往来", "新增收付款", billNo, null, amount.toPlainString());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("billNo", billNo);
        data.put("status", "DRAFT");
        return billNo;
    }

    @Transactional
    public Map<String, Object> paymentAction(String billNo, String action, String reason) {
        Auth.require("FINANCE", "ADMIN");
        Map<String, Object> bill = mustPayment(billNo);
        String status = String.valueOf(bill.get("status"));
        String billType = "IN".equals(bill.get("direction")) ? "SK" : "FK";
        if ("SUBMIT".equals(action)) {
            support.requireState(status, action);
            db.update("UPDATE fi_payment SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
            support.openFlow(billType, billNo, "待审核收付款 " + billNo);
        } else if ("AUDIT".equals(action)) {
            if (!"SUBMITTED".equals(status) && !"AUDIT1".equals(status)) {
                throw BizException.of(30003, "当前状态不能审核");
            }
            support.passNode(billType, billNo);
            if ("SUBMITTED".equals(status)) {
                db.update("UPDATE fi_payment SET status='AUDIT1', audit1_by=?, version=version+1 WHERE bill_no=?", Auth.get().account, billNo);
            } else {
                if (Auth.get().account.equals(String.valueOf(bill.get("audit1By")))) {
                    throw BizException.of(30003, "二级审核不能与一级审核为同一人");
                }
                Auth.require("ADMIN");
                db.update("UPDATE fi_payment SET status='AUDITED', audit2_by=?, version=version+1 WHERE bill_no=?", Auth.get().account, billNo);
                support.doneTodos(billType, billNo);
            }
        } else if ("VOID".equals(action)) {
            if (reason == null || reason.isBlank()) {
                throw BizException.of(10001, "作废原因不能为空");
            }
            if (Vals.dec(bill.get("usedAmount")).signum() > 0) {
                throw BizException.of(30008, "收付款单已核销，不能作废");
            }
            db.update("UPDATE fi_payment SET status='VOIDED', version=version+1 WHERE bill_no=?", billNo);
            support.doneTodos(billType, billNo);
            support.log("往来", "作废收付款", billNo, status, reason);
        } else {
            throw BizException.of(10001, "不支持的动作 " + action);
        }
        Map<String, Object> now = mustPayment(billNo);
        return Map.of("billNo", billNo, "status", now.get("status"));
    }

    @Transactional
    public Map<String, Object> settle(Map<String, Object> body) {
        Auth.require("FINANCE");
        String settleType = Vals.req(body, "settleType", "核销类型");
        if (!"AR".equals(settleType) && !"AP".equals(settleType)) {
            throw BizException.of(10001, "核销类型只能是 AR 或 AP");
        }
        String paymentNo = Vals.req(body, "paymentNo", "收付款单号");
        Map<String, Object> payment = mustPayment(paymentNo);
        if (!"AUDITED".equals(payment.get("status"))) {
            throw BizException.of(30003, "收付款单未审核，不能核销");
        }
        String expect = "AR".equals(settleType) ? "IN" : "OUT";
        if (!expect.equals(payment.get("direction"))) {
            throw BizException.of(10001, "收款单只能核销应收，付款单只能核销应付");
        }
        List<Map<String, Object>> items = Vals.items(body);
        BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        for (Map<String, Object> item : items) {
            total = total.add(Vals.num(item.get("amount"), "核销金额", 2, true));
        }
        BigDecimal unused = Vals.dec(payment.get("amount")).subtract(Vals.dec(payment.get("usedAmount")));
        if (total.compareTo(unused) > 0) {
            throw BizException.of(30014, "核销金额超过收付款单可用金额 " + unused.setScale(2, RoundingMode.HALF_UP).toPlainString());
        }
        String settleNo = support.nextNo("HX");
        int line = 1;
        int payN = db.update("UPDATE fi_payment SET used_amount=used_amount+?, version=version+1 WHERE bill_no=? AND amount-used_amount>=?",
                total, paymentNo, total);
        if (payN == 0) {
            throw BizException.of(30014, "核销金额超过收付款单可用金额 " + unused.setScale(2, RoundingMode.HALF_UP).toPlainString());
        }
        for (Map<String, Object> item : items) {
            long arId = Long.parseLong(Vals.req(item, "arApId", "应收应付标识"));
            BigDecimal amt = Vals.num(item.get("amount"), "核销金额", 2, true);
            if (amt.signum() <= 0) {
                throw BizException.of(10001, "核销金额必须大于 0");
            }
            Map<String, Object> ar = db.one("SELECT * FROM fi_ar_ap WHERE id=?", arId);
            if (ar == null || !"OPEN".equals(ar.get("status")) || !settleType.equals(ar.get("direction"))) {
                throw BizException.of(10001, "应收应付记录不存在或已关闭：" + arId);
            }
            if (!String.valueOf(payment.get("partnerCode")).equals(String.valueOf(ar.get("partnerCode")))) {
                throw BizException.of(10001, "收付款单与往来记录的往来单位不一致");
            }
            BigDecimal open = Vals.dec(ar.get("amount")).subtract(Vals.dec(ar.get("settledAmount")));
            if (amt.compareTo(open) > 0) {
                throw BizException.of(30007, "核销金额超过单据 " + ar.get("sourceBill") + " 未核销余额 " + open.setScale(2, RoundingMode.HALF_UP).toPlainString());
            }
            int n = db.update("UPDATE fi_ar_ap SET settled_amount=settled_amount+? WHERE id=? AND amount-settled_amount>=?", amt, arId, amt);
            if (n == 0) {
                throw BizException.of(30007, "核销金额超过单据 " + ar.get("sourceBill") + " 未核销余额 " + open.setScale(2, RoundingMode.HALF_UP).toPlainString());
            }
            Map<String, Object> after = db.one("SELECT amount, settled_amount FROM fi_ar_ap WHERE id=?", arId);
            if (Vals.dec(after.get("amount")).compareTo(Vals.dec(after.get("settledAmount"))) == 0) {
                db.update("UPDATE fi_ar_ap SET status='CLOSED' WHERE id=?", arId);
            }
            db.update("""
                    INSERT INTO fi_settlement(id, settle_no, line_no, direction, ar_ap_id, payment_no, amount, settle_date, status, operator_account, created_at)
                    VALUES (?,?,?,?,?,?,?,?,'SETTLED',?,?)
                    """, Ids.next(), settleNo, line++, settleType, arId, paymentNo, amt, java.sql.Date.valueOf(Vals.today()), Auth.get().account, support.ts());
        }
        support.log("往来", "核销", settleNo, paymentNo, total.toPlainString());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("settleNo", settleNo);
        data.put("totalAmount", total);
        data.put("status", "SETTLED");
        return data;
    }

    @Transactional
    public Map<String, Object> autoSettle(String paymentNo) {
        Auth.require("FINANCE");
        Map<String, Object> payment = mustPayment(paymentNo);
        String direction = "IN".equals(payment.get("direction")) ? "AR" : "AP";
        List<Map<String, Object>> opens = db.list("""
                SELECT * FROM fi_ar_ap WHERE status='OPEN' AND direction=? AND partner_code=? AND amount>settled_amount
                ORDER BY due_date, id
                """, direction, payment.get("partnerCode"));
        BigDecimal unused = Vals.dec(payment.get("amount")).subtract(Vals.dec(payment.get("usedAmount")));
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> ar : opens) {
            if (unused.signum() <= 0) {
                break;
            }
            BigDecimal open = Vals.dec(ar.get("amount")).subtract(Vals.dec(ar.get("settledAmount")));
            BigDecimal take = open.min(unused).setScale(2, RoundingMode.HALF_UP);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("arApId", String.valueOf(ar.get("id")));
            item.put("amount", take.toPlainString());
            items.add(item);
            unused = unused.subtract(take);
        }
        if (items.isEmpty()) {
            throw BizException.of(10001, "没有可自动匹配的未核销记录");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("settleType", direction);
        body.put("paymentNo", paymentNo);
        body.put("items", items);
        return settle(body);
    }

    @Transactional
    public void reverse(String settleNo, String reason) {
        Auth.require("FINANCE");
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "反核销原因不能为空");
        }
        List<Map<String, Object>> lines = db.list("SELECT * FROM fi_settlement WHERE settle_no=? AND status='SETTLED'", settleNo);
        if (lines.isEmpty()) {
            throw BizException.of(30008, "核销记录不存在或已反核销");
        }
        for (Map<String, Object> line : lines) {
            BigDecimal amt = Vals.dec(line.get("amount"));
            db.update("UPDATE fi_ar_ap SET settled_amount=settled_amount-?, status='OPEN' WHERE id=? AND settled_amount>=?",
                    amt, Long.valueOf(String.valueOf(line.get("arApId"))), amt);
            db.update("UPDATE fi_payment SET used_amount=used_amount-? WHERE bill_no=? AND used_amount>=?",
                    amt, line.get("paymentNo"), amt);
            db.update("UPDATE fi_settlement SET status='REVERSED', reason=?, operator_account=? WHERE id=?",
                    reason, Auth.get().account, Long.valueOf(String.valueOf(line.get("id"))));
        }
        support.log("往来", "反核销", settleNo, "SETTLED", reason);
    }

    public List<Map<String, Object>> statement(String partner, LocalDate from, LocalDate to) {
        List<Map<String, Object>> docs = db.list("""
                SELECT * FROM fi_ar_ap WHERE partner_code=? AND status<>'VOID' ORDER BY bill_date, id
                """, partner);
        List<Map<String, Object>> settles = db.list("""
                SELECT s.*, a.partner_code FROM fi_settlement s JOIN fi_ar_ap a ON a.id=s.ar_ap_id
                WHERE a.partner_code=? AND s.status='SETTLED'
                """, partner);
        BigDecimal begin = BigDecimal.ZERO;
        BigDecimal increase = BigDecimal.ZERO;
        BigDecimal decrease = BigDecimal.ZERO;
        for (Map<String, Object> doc : docs) {
            LocalDate d = LocalDate.parse(String.valueOf(doc.get("billDate")));
            BigDecimal amt = Vals.dec(doc.get("amount"));
            if (d.isBefore(from)) {
                begin = begin.add(amt);
            } else if (!d.isAfter(to)) {
                increase = increase.add(amt);
            }
        }
        for (Map<String, Object> s : settles) {
            LocalDate d = LocalDate.parse(String.valueOf(s.get("settleDate")));
            BigDecimal amt = Vals.dec(s.get("amount"));
            if (d.isBefore(from)) {
                begin = begin.subtract(amt);
            } else if (!d.isAfter(to)) {
                decrease = decrease.add(amt);
            }
        }
        BigDecimal rebate = rebateOf(partner, increase);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("partnerCode", partner);
        row.put("beginAmount", begin.setScale(2, RoundingMode.HALF_UP));
        row.put("increaseAmount", increase.setScale(2, RoundingMode.HALF_UP));
        row.put("decreaseAmount", decrease.setScale(2, RoundingMode.HALF_UP));
        row.put("endAmount", begin.add(increase).subtract(decrease).setScale(2, RoundingMode.HALF_UP));
        row.put("rebateAmount", rebate);
        return List.of(row);
    }

    private BigDecimal rebateOf(String partner, BigDecimal increase) {
        if (increase.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }
        Map<String, Object> cust = db.one("SELECT code FROM md_customer WHERE code=?", partner);
        if (cust == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }
        Map<String, Object> policy = db.one("""
                SELECT rebate_rule FROM md_price WHERE status='ENABLED' AND rebate_rule IS NOT NULL
                  AND (target_code=? OR target_type='STANDARD') ORDER BY CASE WHEN target_code=? THEN 0 ELSE 1 END LIMIT 1
                """, partner, partner);
        if (policy == null || policy.get("rebateRule") == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }
        String rule = String.valueOf(policy.get("rebateRule"));
        if (rule.startsWith("RATE:")) {
            BigDecimal rate = new BigDecimal(rule.substring(5));
            return increase.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
    }

    public List<Map<String, Object>> aging(LocalDate statDate, String direction) {
        List<Map<String, Object>> rows = db.list("""
                SELECT * FROM fi_ar_ap WHERE status='OPEN' AND (? IS NULL OR direction=?)
                """, direction, direction);
        Map<String, Map<String, Object>> grouped = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            BigDecimal bal = Vals.dec(row.get("amount")).subtract(Vals.dec(row.get("settledAmount")));
            if (bal.signum() == 0) {
                continue;
            }
            LocalDate due = LocalDate.parse(String.valueOf(row.get("dueDate")));
            long days = ChronoUnit.DAYS.between(due, statDate);
            String bucket = days <= 30 ? "d30" : days <= 60 ? "d60" : days <= 90 ? "d90" : "d90p";
            String key = row.get("partnerCode") + "|" + row.get("direction");
            Map<String, Object> g = grouped.computeIfAbsent(key, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("partnerCode", row.get("partnerCode"));
                m.put("direction", row.get("direction"));
                m.put("d30", BigDecimal.ZERO);
                m.put("d60", BigDecimal.ZERO);
                m.put("d90", BigDecimal.ZERO);
                m.put("d90p", BigDecimal.ZERO);
                return m;
            });
            g.put(bucket, Vals.dec(g.get(bucket)).add(bal).setScale(2, RoundingMode.HALF_UP));
        }
        List<Map<String, Object>> result = new ArrayList<>(grouped.values());
        support.fillNames(result);
        return result;
    }

    public Map<String, Object> mustPayment(String billNo) {
        Map<String, Object> bill = db.one("SELECT * FROM fi_payment WHERE bill_no=? AND deleted=FALSE", billNo);
        if (bill == null) {
            throw BizException.of(10001, "收付款单不存在：" + billNo);
        }
        return bill;
    }
}
