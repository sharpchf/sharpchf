package com.sharpchf.idc.svc;

import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.CurrentUser;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class StockSvc {
    private final Db db;
    private final SupportSvc support;
    private final FiSvc finance;

    public StockSvc(Db db, SupportSvc support, @Lazy FiSvc finance) {
        this.db = db;
        this.support = support;
        this.finance = finance;
    }

    public record Line(String material, String batch, String serial, BigDecimal qty, BigDecimal taxPrice, boolean manual, BigDecimal bookQty) {}

    public Map<String, Object> available(String material, String warehouse, String batch) {
        support.mustMaterial(material);
        support.mustWarehouse(warehouse);
        StringBuilder sql = new StringBuilder("""
                SELECT COALESCE(SUM(b.on_hand),0) on_hand, COALESCE(SUM(b.locked_qty),0) locked_qty,
                       COALESCE(SUM(CASE WHEN s.status IN ('HOLD','PENDING') THEN 0 ELSE b.on_hand - b.locked_qty END),0) available_qty
                FROM wm_balance b
                LEFT JOIN wm_batch_status s ON s.material_code=b.material_code AND s.batch_no=b.batch_no
                WHERE b.material_code=? AND b.warehouse_code=?
                """);
        List<Object> args = new ArrayList<>();
        args.add(material);
        args.add(warehouse);
        if (batch != null && !batch.isBlank()) {
            sql.append(" AND b.batch_no=?");
            args.add(batch);
        }
        Map<String, Object> row = db.one(sql.toString(), args.toArray());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("materialCode", material);
        data.put("warehouseCode", warehouse);
        data.put("batchNo", batch);
        data.put("onHandQty", scale4(Vals.dec(row.get("onHand"))));
        data.put("lockedQty", scale4(Vals.dec(row.get("lockedQty"))));
        data.put("availableQty", scale4(Vals.dec(row.get("availableQty"))));
        return data;
    }

    @Transactional
    public Map<String, Object> lock(String sourceBill, int lineNo, String material, String warehouse, BigDecimal qty) {
        Map<String, Object> mat = support.mustMaterial(material);
        support.mustWarehouse(warehouse);
        if (SupportSvc.flag(mat.get("inspectFlag"))) {
            // 锁定时跳过冻结批次，由查询条件处理
        }
        releaseLine(sourceBill, lineNo);
        BigDecimal need = qty;
        List<Map<String, Object>> batches = db.list("""
                SELECT b.* FROM wm_balance b
                LEFT JOIN wm_batch_status s ON s.material_code=b.material_code AND s.batch_no=b.batch_no
                WHERE b.material_code=? AND b.warehouse_code=? AND b.on_hand > b.locked_qty
                  AND (s.status IS NULL OR s.status='AVAILABLE')
                ORDER BY b.batch_no
                """, material, warehouse);
        BigDecimal avail = BigDecimal.ZERO;
        for (Map<String, Object> batch : batches) {
            avail = avail.add(Vals.dec(batch.get("onHand")).subtract(Vals.dec(batch.get("lockedQty"))));
        }
        for (Map<String, Object> batch : batches) {
            if (need.signum() <= 0) {
                break;
            }
            BigDecimal free = Vals.dec(batch.get("onHand")).subtract(Vals.dec(batch.get("lockedQty")));
            if (free.signum() <= 0) {
                continue;
            }
            BigDecimal take = free.min(need).setScale(4, RoundingMode.HALF_UP);
            int n = db.update("""
                    UPDATE wm_balance SET locked_qty = locked_qty + ?, version = version + 1, updated_at=?
                    WHERE id=? AND on_hand - locked_qty >= ?
                    """, take, support.ts(), Long.valueOf(String.valueOf(batch.get("id"))), take);
            if (n == 0) {
                throw BizException.of(30002, shortage(material, warehouse, String.valueOf(batch.get("batchNo")), free, take));
            }
            LocalDateTime exp = Vals.now().plusDays(support.lockDays());
            db.update("""
                    INSERT INTO wm_lock(id, source_bill, source_line, batch_no, material_code, warehouse_code, qty, status, expire_at, created_at)
                    VALUES (?,?,?,?,?,?,?,'LOCKED',?,?)
                    """, Ids.next(), sourceBill, lineNo, batch.get("batchNo"), material, warehouse, take, support.ts(exp), support.ts());
            need = need.subtract(take);
        }
        if (need.signum() > 0) {
            throw BizException.of(30002, shortage(material, warehouse, "", avail, qty));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sourceBill", sourceBill);
        data.put("lineNo", lineNo);
        data.put("lockedQty", qty);
        return data;
    }

    @Transactional
    public void releaseBillLocks(String sourceBill) {
        List<Map<String, Object>> locks = db.list("SELECT * FROM wm_lock WHERE source_bill=? AND status='LOCKED'", sourceBill);
        for (Map<String, Object> lock : locks) {
            unlockRow(lock);
        }
    }

    private void releaseLine(String sourceBill, int lineNo) {
        List<Map<String, Object>> locks = db.list("SELECT * FROM wm_lock WHERE source_bill=? AND source_line=? AND status='LOCKED'", sourceBill, lineNo);
        for (Map<String, Object> lock : locks) {
            unlockRow(lock);
        }
    }

    private void unlockRow(Map<String, Object> lock) {
        BigDecimal qty = Vals.dec(lock.get("qty"));
        db.update("""
                UPDATE wm_balance SET locked_qty = locked_qty - ?, version = version + 1, updated_at=?
                WHERE material_code=? AND warehouse_code=? AND batch_no=? AND locked_qty >= ?
                """, qty, support.ts(), lock.get("materialCode"), lock.get("warehouseCode"), lock.get("batchNo"), qty);
        db.update("UPDATE wm_lock SET status='RELEASED' WHERE id=?", Long.valueOf(String.valueOf(lock.get("id"))));
    }

    @Scheduled(fixedDelay = 3600_000)
    @Transactional
    public void releaseExpired() {
        List<Map<String, Object>> locks = db.list("SELECT * FROM wm_lock WHERE status='LOCKED' AND expire_at < ?", support.ts());
        for (Map<String, Object> lock : locks) {
            unlockRow(lock);
        }
    }

    @Transactional
    public String createBill(String type, String warehouse, String counterWh, String partner, String partnerType,
                             String sourceBill, String sourceType, String remark, List<Line> lines) {
        if (lines == null || lines.isEmpty()) {
            throw BizException.of(10001, "明细至少一行");
        }
        Vals.remark(remark);
        if (warehouse != null) {
            support.mustWarehouse(warehouse);
        }
        if (counterWh != null) {
            support.mustWarehouse(counterWh);
        }
        String billNo = support.nextNo(prefix(type));
        BigDecimal amount = BigDecimal.ZERO;
        int lineNo = 1;
        for (Line line : lines) {
            Map<String, Object> mat = support.mustMaterial(line.material());
            if (SupportSvc.flag(mat.get("batchFlag")) && (line.batch() == null || line.batch().isBlank())) {
                throw BizException.of(10001, "物料 " + line.material() + " 启用批号管理，批号不能为空");
            }
            if (SupportSvc.flag(mat.get("serialFlag"))) {
                if (line.serial() == null || line.serial().isBlank()) {
                    throw BizException.of(10001, "物料 " + line.material() + " 启用序列号管理，序列号不能为空");
                }
                if (line.qty().compareTo(BigDecimal.ONE.setScale(4, RoundingMode.UNNECESSARY)) != 0) {
                    throw BizException.of(10001, "序列号物料每行数量必须为 1");
                }
            }
            BigDecimal price = line.taxPrice() == null ? BigDecimal.ZERO.setScale(6, RoundingMode.UNNECESSARY) : line.taxPrice();
            BigDecimal lineAmt = Vals.money(line.qty(), price);
            amount = amount.add(lineAmt);
            String wh = line.bookQty() != null && warehouse == null ? null : warehouse;
            db.update("""
                    INSERT INTO wm_bill_d(id, bill_no, line_no, material_code, batch_no, serial_no, qty, price, amount, warehouse_code, manual_flag, book_qty)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
                    """, Ids.next(), billNo, lineNo++, line.material(), blankBatch(line.batch()), emptyToNull(line.serial()),
                    line.qty(), price, lineAmt, wh, line.manual(), line.bookQty());
        }
        CurrentUser user = Auth.get();
        db.update("""
                INSERT INTO wm_bill(id, bill_no, bill_type, warehouse_code, counter_wh, partner_code, partner_type, source_bill, source_type,
                    status, amount, posting_no, remark, dept_code, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,?,?,?,?,'DRAFT',?,0,?,?,?,?,1,FALSE)
                """, Ids.next(), billNo, type, warehouse, counterWh, partner, partnerType, sourceBill, sourceType,
                amount, remark, user.dept, user.account, support.ts());
        support.log("库存", "新增", billNo, null, type);
        return billNo;
    }

    @Transactional
    public Map<String, Object> submit(String billNo) {
        Map<String, Object> bill = mustBill(billNo);
        support.assertOwn(str(bill.get("createdBy")), str(bill.get("deptCode")));
        support.requireState(str(bill.get("status")), "SUBMIT");
        String type = str(bill.get("billType"));
        if ("WO".equals(type) || "MI".equals(type)) {
            ensureOutboundCovered(bill);
        }
        db.update("UPDATE wm_bill SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
        support.openFlow(type, billNo, "待审核出入库单 " + billNo);
        support.log("库存", "提交", billNo, "DRAFT", "SUBMITTED");
        return actionResult(billNo, false, 0);
    }

    @Transactional
    public Map<String, Object> audit(String billNo) {
        Auth.require("WH_LEAD");
        Map<String, Object> bill = mustBill(billNo);
        if (!"SUBMITTED".equals(bill.get("status"))) {
            throw BizException.of(30003, "只有已提交的出入库单可以审核");
        }
        support.passNode(str(bill.get("billType")), billNo);
        int posting = Vals.integer(bill.get("postingNo")) + 1;
        String type = str(bill.get("billType"));
        int rows = switch (type) {
            case "WI", "PI", "RI" -> postIn(bill, posting);
            case "WO", "MI" -> postOut(bill, posting);
            case "TF" -> postTransfer(bill, posting);
            case "PD" -> postCount(bill, posting);
            default -> throw BizException.of(10001, "不支持的单据类型 " + type);
        };
        if ("WI".equals(type)) {
            finance.register("AP", str(bill.get("partnerCode")), billNo, Vals.dec(bill.get("amount")), Vals.today(), accountDaysSupplier(str(bill.get("partnerCode"))));
            markArrivalExecuted(billNo);
        } else if ("WO".equals(type)) {
            finance.register("AR", str(bill.get("partnerCode")), billNo, Vals.dec(bill.get("amount")), Vals.today(), accountDaysCustomer(str(bill.get("partnerCode"))));
            addShipped(str(bill.get("sourceBill")), lines(billNo), false);
        } else if ("RI".equals(type)) {
            finance.register("AR", str(bill.get("partnerCode")), billNo, Vals.dec(bill.get("amount")).negate(), Vals.today(), accountDaysCustomer(str(bill.get("partnerCode"))));
            addReturned(str(bill.get("sourceBill")), lines(billNo), false);
        } else if ("PI".equals(type)) {
            addInbound(str(bill.get("sourceBill")), lines(billNo), false);
        }
        db.update("UPDATE wm_bill SET status='AUDITED', posting_no=?, audit_by=?, audit_at=?, version=version+1 WHERE bill_no=?",
                posting, Auth.get().account, support.ts(), billNo);
        support.doneTodos(type, billNo);
        support.tell(str(bill.get("createdBy")), "出入库单已审核", billNo + " 已记账");
        support.log("库存", "审核", billNo, "SUBMITTED", "AUDITED");
        Map<String, Object> data = actionResult(billNo, true, rows);
        data.put("status", "AUDITED");
        return data;
    }

    @Transactional
    public Map<String, Object> unaudit(String billNo, String reason) {
        Auth.require("WH_LEAD");
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "反审核原因不能为空");
        }
        Map<String, Object> bill = mustBill(billNo);
        support.requireState(str(bill.get("status")), "UNAUDIT");
        assertArOpen(billNo);
        int posting = Vals.integer(bill.get("postingNo"));
        reversePosting(bill, posting, reason);
        finance.voidBySource(billNo);
        String type = str(bill.get("billType"));
        if ("WO".equals(type)) {
            addShipped(str(bill.get("sourceBill")), lines(billNo), true);
            restoreLocks(bill);
        } else if ("RI".equals(type)) {
            addReturned(str(bill.get("sourceBill")), lines(billNo), true);
        } else if ("PI".equals(type)) {
            addInbound(str(bill.get("sourceBill")), lines(billNo), true);
        } else if ("WI".equals(type)) {
            db.update("UPDATE pu_arrival SET status='PENDING' WHERE inbound_bill_no=?", billNo);
        } else if ("MI".equals(type)) {
            restoreLocks(bill);
        }
        db.update("UPDATE wm_bill SET status='SUBMITTED', version=version+1 WHERE bill_no=?", billNo);
        support.log("库存", "反审核", billNo, "AUDITED", reason);
        return actionResult(billNo, true, 0);
    }

    @Transactional
    public void voidBill(String billNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "作废原因不能为空");
        }
        Map<String, Object> bill = mustBill(billNo);
        String status = str(bill.get("status"));
        if ("DRAFT".equals(status)) {
            throw BizException.of(30003, "草稿请直接删除，不能作废");
        }
        if ("AUDITED".equals(status)) {
            unaudit(billNo, reason);
        }
        releaseOwnedLocks(billNo);
        db.update("UPDATE wm_bill SET status='VOIDED', version=version+1 WHERE bill_no=?", billNo);
        support.doneTodos(str(bill.get("billType")), billNo);
        if ("WI".equals(bill.get("billType"))) {
            db.update("UPDATE pu_arrival SET status='VOIDED' WHERE inbound_bill_no=?", billNo);
        }
        support.log("库存", "作废", billNo, status, reason);
    }

    @Transactional
    public void deleteDraft(String billNo) {
        Map<String, Object> bill = mustBill(billNo);
        if (!"DRAFT".equals(bill.get("status"))) {
            throw BizException.of(30003, "仅草稿可以删除");
        }
        support.assertOwn(str(bill.get("createdBy")), str(bill.get("deptCode")));
        db.update("DELETE FROM wm_bill_d WHERE bill_no=?", billNo);
        db.update("DELETE FROM wm_bill WHERE bill_no=?", billNo);
        support.log("库存", "删除", billNo, "DRAFT", null);
    }

    public Map<String, Object> mustBill(String billNo) {
        Map<String, Object> bill = db.one("SELECT * FROM wm_bill WHERE bill_no=? AND deleted=FALSE", billNo);
        if (bill == null) {
            throw BizException.of(10001, "出入库单不存在：" + billNo);
        }
        support.assertOwn(str(bill.get("createdBy")), str(bill.get("deptCode")));
        return bill;
    }

    public List<Map<String, Object>> lines(String billNo) {
        return db.list("SELECT * FROM wm_bill_d WHERE bill_no=? ORDER BY line_no", billNo);
    }

    private int postIn(Map<String, Object> bill, int posting) {
        String type = str(bill.get("billType"));
        List<Map<String, Object>> details = lines(str(bill.get("billNo")));
        for (Map<String, Object> line : details) {
            assertInboundInspect(type, bill, line);
            applyDelta(line, str(bill.get("warehouseCode")), Vals.dec(line.get("qty")), Vals.dec(line.get("amount")), true);
            writeLedger(bill, line, str(bill.get("warehouseCode")), "IN", Vals.dec(line.get("qty")), Vals.dec(line.get("price")), Vals.dec(line.get("amount")), posting);
            writeFlow(str(line.get("batchNo")), str(line.get("serialNo")), "IN", str(bill.get("sourceBill")), str(bill.get("sourceType")), str(bill.get("billNo")),
                    Vals.dec(line.get("qty")), str(bill.get("partnerCode")), false, type);
            moveSerial(str(line.get("serialNo")), str(line.get("materialCode")), str(line.get("batchNo")), str(bill.get("warehouseCode")), "IN_STOCK");
            setBatchStatus(str(line.get("materialCode")), str(line.get("batchNo")), "AVAILABLE", null);
        }
        return details.size();
    }

    private int postOut(Map<String, Object> bill, int posting) {
        List<Map<String, Object>> details = lines(str(bill.get("billNo")));
        for (Map<String, Object> line : details) {
            BigDecimal qty = Vals.dec(line.get("qty"));
            String lockBill = str(bill.get("sourceBill"));
            BigDecimal ours = ourLock(lockBill, str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")));
            if (ours.signum() == 0) {
                lockBill = str(bill.get("billNo"));
                ours = ourLock(lockBill, str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")));
            }
            BigDecimal consume = ours.min(qty);
            Map<String, Object> bal = balance(str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")));
            if (bal == null) {
                throw BizException.of(30001, shortage(str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")), BigDecimal.ZERO, qty));
            }
            BigDecimal onHand = Vals.dec(bal.get("onHand"));
            BigDecimal locked = Vals.dec(bal.get("lockedQty"));
            BigDecimal amount = Vals.dec(bal.get("amount"));
            BigDecimal freePlusOurs = onHand.subtract(locked).add(consume);
            if (onHand.compareTo(qty) < 0 || freePlusOurs.compareTo(qty) < 0) {
                throw BizException.of(30001, shortage(str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")), onHand.subtract(locked), qty));
            }
            BigDecimal outAmt = onHand.signum() == 0 ? BigDecimal.ZERO : amount.multiply(qty).divide(onHand, 2, RoundingMode.HALF_UP);
            int n = db.update("""
                    UPDATE wm_balance SET on_hand=on_hand-?, locked_qty=locked_qty-?, amount=amount-?, version=version+1, updated_at=?
                    WHERE id=? AND on_hand>=? AND locked_qty>=? AND on_hand-locked_qty+?>=?
                    """, qty, consume, outAmt, support.ts(), Long.valueOf(String.valueOf(bal.get("id"))), qty, consume, consume, qty);
            if (n == 0) {
                throw BizException.of(30001, shortage(str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")), onHand.subtract(locked), qty));
            }
            consumeLockQty(lockBill, str(line.get("materialCode")), str(line.get("batchNo")), consume);
            BigDecimal price = qty.signum() == 0 ? BigDecimal.ZERO : outAmt.divide(qty, 6, RoundingMode.HALF_UP);
            db.update("UPDATE wm_bill_d SET price=?, amount=? WHERE id=?", price, outAmt, Long.valueOf(String.valueOf(line.get("id"))));
            line.put("price", price);
            line.put("amount", outAmt);
            writeLedger(bill, line, str(bill.get("warehouseCode")), "OUT", qty, price, outAmt, posting);
            String dest = "WO".equals(bill.get("billType")) ? str(bill.get("partnerCode")) : str(bill.get("sourceBill"));
            boolean broken = dest == null || dest.isBlank();
            writeFlow(str(line.get("batchNo")), str(line.get("serialNo")), "OUT", str(bill.get("billNo")), str(bill.get("billType")), broken ? null : dest,
                    qty, str(bill.get("partnerCode")), broken, broken ? "出库未记录去向" : null);
            if (line.get("serialNo") != null) {
                moveSerial(str(line.get("serialNo")), str(line.get("materialCode")), str(line.get("batchNo")),
                        "WO".equals(bill.get("billType")) ? str(bill.get("partnerCode")) : str(bill.get("sourceBill")),
                        "WO".equals(bill.get("billType")) ? "SOLD" : "ISSUED");
            }
        }
        refreshAmount(str(bill.get("billNo")));
        return details.size();
    }

    private int postTransfer(Map<String, Object> bill, int posting) {
        String from = str(bill.get("warehouseCode"));
        String to = str(bill.get("counterWh"));
        if (from == null || to == null || from.equals(to)) {
            throw BizException.of(10001, "调拨的调出仓与调入仓不能相同");
        }
        List<Map<String, Object>> details = lines(str(bill.get("billNo")));
        for (Map<String, Object> line : details) {
            BigDecimal qty = Vals.dec(line.get("qty"));
            Map<String, Object> bal = balance(str(line.get("materialCode")), from, str(line.get("batchNo")));
            if (bal == null) {
                throw BizException.of(30001, shortage(str(line.get("materialCode")), from, str(line.get("batchNo")), BigDecimal.ZERO, qty));
            }
            BigDecimal onHand = Vals.dec(bal.get("onHand"));
            BigDecimal locked = Vals.dec(bal.get("lockedQty"));
            BigDecimal amount = Vals.dec(bal.get("amount"));
            if (onHand.subtract(locked).compareTo(qty) < 0) {
                throw BizException.of(30001, shortage(str(line.get("materialCode")), from, str(line.get("batchNo")), onHand.subtract(locked), qty));
            }
            BigDecimal moveAmt = onHand.signum() == 0 ? BigDecimal.ZERO : amount.multiply(qty).divide(onHand, 2, RoundingMode.HALF_UP);
            int n = db.update("""
                    UPDATE wm_balance SET on_hand=on_hand-?, amount=amount-?, version=version+1, updated_at=?
                    WHERE id=? AND on_hand-locked_qty>=?
                    """, qty, moveAmt, support.ts(), Long.valueOf(String.valueOf(bal.get("id"))), qty);
            if (n == 0) {
                throw BizException.of(30001, shortage(str(line.get("materialCode")), from, str(line.get("batchNo")), onHand.subtract(locked), qty));
            }
            BigDecimal price = qty.signum() == 0 ? BigDecimal.ZERO : moveAmt.divide(qty, 6, RoundingMode.HALF_UP);
            addAmount(str(line.get("materialCode")), to, str(line.get("batchNo")), qty, moveAmt);
            writeLedger(bill, line, from, "OUT", qty, price, moveAmt, posting);
            writeLedger(bill, line, to, "IN", qty, price, moveAmt, posting);
            writeFlow(str(line.get("batchNo")), str(line.get("serialNo")), "OUT", from, "TF", to, qty, null, false, "调拨");
            moveSerial(str(line.get("serialNo")), str(line.get("materialCode")), str(line.get("batchNo")), to, "IN_STOCK");
        }
        return details.size();
    }

    private int postCount(Map<String, Object> bill, int posting) {
        List<Map<String, Object>> details = lines(str(bill.get("billNo")));
        for (Map<String, Object> line : details) {
            BigDecimal actual = Vals.dec(line.get("qty"));
            Map<String, Object> bal = balance(str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")));
            BigDecimal book = bal == null ? BigDecimal.ZERO.setScale(4, RoundingMode.UNNECESSARY) : Vals.dec(bal.get("onHand")).setScale(4, RoundingMode.HALF_UP);
            db.update("UPDATE wm_bill_d SET book_qty=? WHERE id=?", book, Long.valueOf(String.valueOf(line.get("id"))));
            BigDecimal diff = actual.subtract(book);
            if (diff.signum() == 0) {
                continue;
            }
            if (diff.signum() > 0) {
                BigDecimal price = bal == null || book.signum() == 0 ? BigDecimal.ZERO : Vals.dec(bal.get("amount")).divide(book, 6, RoundingMode.HALF_UP);
                BigDecimal amt = diff.multiply(price).setScale(2, RoundingMode.HALF_UP);
                addAmount(str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")), diff, amt);
                writeLedger(bill, line, str(bill.get("warehouseCode")), "IN", diff, price, amt, posting);
            } else {
                BigDecimal qty = diff.abs();
                BigDecimal amount = Vals.dec(bal.get("amount"));
                BigDecimal outAmt = book.signum() == 0 ? BigDecimal.ZERO : amount.multiply(qty).divide(book, 2, RoundingMode.HALF_UP);
                int n = db.update("""
                        UPDATE wm_balance SET on_hand=on_hand-?, amount=amount-?, version=version+1, updated_at=?
                        WHERE id=? AND on_hand-locked_qty>=?
                        """, qty, outAmt, support.ts(), Long.valueOf(String.valueOf(bal.get("id"))), qty);
                if (n == 0) {
                    throw BizException.of(30001, "盘亏后可用量不足，物料 " + line.get("materialCode"));
                }
                BigDecimal price = qty.signum() == 0 ? BigDecimal.ZERO : outAmt.divide(qty, 6, RoundingMode.HALF_UP);
                writeLedger(bill, line, str(bill.get("warehouseCode")), "OUT", qty, price, outAmt, posting);
            }
        }
        return details.size();
    }

    private void reversePosting(Map<String, Object> bill, int posting, String reason) {
        List<Map<String, Object>> ledgers = db.list("SELECT * FROM wm_ledger WHERE source_bill=? AND posting_no=? ORDER BY id", bill.get("billNo"), posting);
        for (Map<String, Object> row : ledgers) {
            boolean inbound = "IN".equals(row.get("direction"));
            BigDecimal qty = Vals.dec(row.get("qty"));
            BigDecimal amount = Vals.dec(row.get("amount"));
            if (inbound) {
                Map<String, Object> bal = balance(str(row.get("materialCode")), str(row.get("warehouseCode")), str(row.get("batchNo")));
                if (bal == null || Vals.dec(bal.get("onHand")).subtract(Vals.dec(bal.get("lockedQty"))).compareTo(qty) < 0) {
                    throw BizException.of(30001, "冲销失败，物料 " + row.get("materialCode") + " 库存已被后续业务占用");
                }
                db.update("""
                        UPDATE wm_balance SET on_hand=on_hand-?, amount=amount-?, version=version+1, updated_at=?
                        WHERE id=? AND on_hand-locked_qty>=?
                        """, qty, amount, support.ts(), Long.valueOf(String.valueOf(bal.get("id"))), qty);
            } else {
                addAmount(str(row.get("materialCode")), str(row.get("warehouseCode")), str(row.get("batchNo")), qty, amount);
            }
            String opposite = inbound ? "OUT" : "IN";
            Map<String, Object> after = balance(str(row.get("materialCode")), str(row.get("warehouseCode")), str(row.get("batchNo")));
            db.update("""
                    INSERT INTO wm_ledger(id, material_code, warehouse_code, batch_no, bill_type, direction, qty, price, amount, balance_qty, balance_amount,
                        source_bill, source_line, posting_no, partner_code, occurred_at)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, Ids.next(), row.get("materialCode"), row.get("warehouseCode"), row.get("batchNo"), row.get("billType"), opposite,
                    qty, row.get("price"), amount,
                    after == null ? BigDecimal.ZERO : Vals.dec(after.get("onHand")),
                    after == null ? BigDecimal.ZERO : Vals.dec(after.get("amount")),
                    row.get("sourceBill"), row.get("sourceLine"), posting, row.get("partnerCode"), support.ts());
            writeFlow(str(row.get("batchNo")), null, opposite, str(bill.get("billNo")), "REVERSE", null, qty, null, false, "反审核冲销：" + reason);
        }
    }

    private void assertInboundInspect(String type, Map<String, Object> bill, Map<String, Object> line) {
        Map<String, Object> mat = support.mustMaterial(str(line.get("materialCode")));
        if (!SupportSvc.flag(mat.get("inspectFlag"))) {
            return;
        }
        String need = switch (type) {
            case "WI" -> "IQ";
            case "PI" -> "PQ";
            case "RI" -> "RT";
            default -> null;
        };
        if (need == null) {
            return;
        }
        String source = "PI".equals(type) ? str(bill.get("sourceBill")) : str(bill.get("billNo"));
        Map<String, Object> qc = db.one("""
                SELECT conclusion FROM qc_inspection
                WHERE deleted=FALSE AND status='AUDITED' AND inspect_type=? AND material_code=? AND source_bill=?
                  AND conclusion IN ('PASS','CONCESSION')
                ORDER BY judged_at DESC LIMIT 1
                """, need, line.get("materialCode"), source);
        if (qc == null) {
            throw BizException.of(30009, "物料 " + line.get("materialCode") + " 检验未完成，不允许入库");
        }
    }

    private void ensureOutboundCovered(Map<String, Object> bill) {
        String source = str(bill.get("sourceBill"));
        for (Map<String, Object> line : lines(str(bill.get("billNo")))) {
            BigDecimal qty = Vals.dec(line.get("qty"));
            if (source != null) {
                BigDecimal ours = ourLock(source, str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")));
                if (ours.compareTo(qty) >= 0) {
                    continue;
                }
            }
            Map<String, Object> avail = available(str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")));
            if (Vals.dec(avail.get("availableQty")).compareTo(qty) < 0) {
                throw BizException.of(30002, shortage(str(line.get("materialCode")), str(bill.get("warehouseCode")), str(line.get("batchNo")), Vals.dec(avail.get("availableQty")), qty));
            }
            if (source == null) {
                lock(str(bill.get("billNo")), Vals.integer(line.get("lineNo")), str(line.get("materialCode")), str(bill.get("warehouseCode")), qty);
            }
        }
    }

    private BigDecimal ourLock(String sourceBill, String material, String warehouse, String batch) {
        if (sourceBill == null) {
            return BigDecimal.ZERO;
        }
        Map<String, Object> row = db.one("""
                SELECT COALESCE(SUM(qty),0) qty FROM wm_lock
                WHERE source_bill=? AND material_code=? AND warehouse_code=? AND batch_no=? AND status='LOCKED'
                """, sourceBill, material, warehouse, blankBatch(batch));
        return row == null ? BigDecimal.ZERO : Vals.dec(row.get("qty"));
    }

    private void consumeLockQty(String sourceBill, String material, String batch, BigDecimal qty) {
        if (sourceBill == null || qty.signum() <= 0) {
            return;
        }
        List<Map<String, Object>> locks = db.list("""
                SELECT * FROM wm_lock WHERE source_bill=? AND material_code=? AND batch_no=? AND status='LOCKED' ORDER BY id
                """, sourceBill, material, blankBatch(batch));
        BigDecimal left = qty;
        for (Map<String, Object> lock : locks) {
            if (left.signum() <= 0) {
                break;
            }
            BigDecimal have = Vals.dec(lock.get("qty"));
            if (have.compareTo(left) <= 0) {
                db.update("UPDATE wm_lock SET status='RELEASED', qty=0 WHERE id=?", Long.valueOf(String.valueOf(lock.get("id"))));
                left = left.subtract(have);
            } else {
                db.update("UPDATE wm_lock SET qty=qty-? WHERE id=?", left, Long.valueOf(String.valueOf(lock.get("id"))));
                left = BigDecimal.ZERO;
            }
        }
    }

    private void restoreLocks(Map<String, Object> bill) {
        String source = str(bill.get("sourceBill"));
        if (source == null) {
            releaseBillLocks(str(bill.get("billNo")));
            return;
        }
        for (Map<String, Object> line : lines(str(bill.get("billNo")))) {
            BigDecimal qty = Vals.dec(line.get("qty"));
            int n = db.update("""
                    UPDATE wm_balance SET locked_qty=locked_qty+?, version=version+1, updated_at=?
                    WHERE material_code=? AND warehouse_code=? AND batch_no=? AND on_hand-locked_qty>=?
                    """, qty, support.ts(), line.get("materialCode"), bill.get("warehouseCode"), blankBatch(str(line.get("batchNo"))), qty);
            if (n == 0) {
                throw BizException.of(30002, "反审核后无法恢复锁定，物料 " + line.get("materialCode"));
            }
            db.update("""
                    INSERT INTO wm_lock(id, source_bill, source_line, batch_no, material_code, warehouse_code, qty, status, expire_at, created_at)
                    VALUES (?,?,?,?,?,?,?,'LOCKED',?,?)
                    """, Ids.next(), source, line.get("lineNo"), blankBatch(str(line.get("batchNo"))), line.get("materialCode"),
                    bill.get("warehouseCode"), qty, support.ts(Vals.now().plusDays(support.lockDays())), support.ts());
        }
    }

    private void releaseOwnedLocks(String billNo) {
        releaseBillLocks(billNo);
    }

    private void applyDelta(Map<String, Object> line, String warehouse, BigDecimal qty, BigDecimal amount, boolean inbound) {
        if (!inbound) {
            return;
        }
        addAmount(str(line.get("materialCode")), warehouse, str(line.get("batchNo")), qty, amount);
    }

    private void addAmount(String material, String warehouse, String batch, BigDecimal qty, BigDecimal amount) {
        String b = blankBatch(batch);
        int n = db.update("""
                UPDATE wm_balance SET on_hand=on_hand+?, amount=amount+?, version=version+1, updated_at=?
                WHERE material_code=? AND warehouse_code=? AND batch_no=?
                """, qty, amount, support.ts(), material, warehouse, b);
        if (n == 0) {
            db.update("""
                    INSERT INTO wm_balance(id, material_code, warehouse_code, batch_no, on_hand, locked_qty, amount, version, updated_at)
                    VALUES (?,?,?,?,?,0,?,0,?)
                    """, Ids.next(), material, warehouse, b, qty, amount, support.ts());
        }
    }

    private void writeLedger(Map<String, Object> bill, Map<String, Object> line, String warehouse, String direction,
                             BigDecimal qty, BigDecimal price, BigDecimal amount, int posting) {
        Map<String, Object> bal = balance(str(line.get("materialCode")), warehouse, str(line.get("batchNo")));
        db.update("""
                INSERT INTO wm_ledger(id, material_code, warehouse_code, batch_no, bill_type, direction, qty, price, amount, balance_qty, balance_amount,
                    source_bill, source_line, posting_no, partner_code, occurred_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, Ids.next(), line.get("materialCode"), warehouse, blankBatch(str(line.get("batchNo"))), bill.get("billType"), direction,
                qty, price, amount,
                bal == null ? BigDecimal.ZERO : Vals.dec(bal.get("onHand")),
                bal == null ? BigDecimal.ZERO : Vals.dec(bal.get("amount")),
                bill.get("billNo"), line.get("lineNo"), posting, bill.get("partnerCode"), support.ts());
    }

    private void writeFlow(String batch, String serial, String direction, String source, String sourceType, String dest,
                           BigDecimal qty, String partner, boolean broken, String remark) {
        if (batch == null || batch.isBlank()) {
            return;
        }
        db.update("""
                INSERT INTO wm_batch_flow(id, batch_no, serial_no, direction, source_bill, source_type, dest_bill, qty, partner_code, occurred_at, breakpoint_flag, remark)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
                """, Ids.next(), batch, emptyToNull(serial), direction, source, sourceType, dest, qty, partner, support.ts(), broken, remark);
    }

    private void moveSerial(String serial, String material, String batch, String location, String status) {
        if (serial == null || serial.isBlank()) {
            return;
        }
        int n = db.update("UPDATE wm_serial SET location=?, status=?, batch_no=?, updated_at=? WHERE serial_no=?",
                location, status, blankBatch(batch), support.ts(), serial);
        if (n == 0) {
            db.update("INSERT INTO wm_serial(serial_no, material_code, batch_no, location, status, updated_at) VALUES (?,?,?,?,?,?)",
                    serial, material, blankBatch(batch), location, status, support.ts());
        }
    }

    public void setBatchStatus(String material, String batch, String status, String inspectionNo) {
        if (batch == null || batch.isBlank()) {
            return;
        }
        int n = db.update("UPDATE wm_batch_status SET status=?, inspection_no=? WHERE material_code=? AND batch_no=?",
                status, inspectionNo, material, batch);
        if (n == 0) {
            db.update("INSERT INTO wm_batch_status(material_code, batch_no, status, inspection_no) VALUES (?,?,?,?)",
                    material, batch, status, inspectionNo);
        }
    }

    private Map<String, Object> balance(String material, String warehouse, String batch) {
        return db.one("SELECT * FROM wm_balance WHERE material_code=? AND warehouse_code=? AND batch_no=?", material, warehouse, blankBatch(batch));
    }

    private void refreshAmount(String billNo) {
        Map<String, Object> sum = db.one("SELECT COALESCE(SUM(amount),0) amount FROM wm_bill_d WHERE bill_no=?", billNo);
        db.update("UPDATE wm_bill SET amount=? WHERE bill_no=?", Vals.dec(sum.get("amount")), billNo);
    }

    private void markArrivalExecuted(String billNo) {
        db.update("UPDATE pu_arrival SET status='EXECUTED' WHERE inbound_bill_no=?", billNo);
    }

    private void addShipped(String orderNo, List<Map<String, Object>> details, boolean reverse) {
        if (orderNo == null) {
            return;
        }
        for (Map<String, Object> line : details) {
            Map<String, Object> src = db.one("SELECT * FROM sd_order_d WHERE bill_no=? AND material_code=? ORDER BY line_no LIMIT 1", orderNo, line.get("materialCode"));
            if (src == null) {
                continue;
            }
            BigDecimal qty = Vals.dec(line.get("qty"));
            if (reverse) {
                db.update("UPDATE sd_order_d SET shipped_qty=shipped_qty-? WHERE id=? AND shipped_qty>=?", qty, Long.valueOf(String.valueOf(src.get("id"))), qty);
            } else {
                db.update("UPDATE sd_order_d SET shipped_qty=shipped_qty+? WHERE id=?", qty, Long.valueOf(String.valueOf(src.get("id"))));
            }
        }
    }

    private void addReturned(String outboundNo, List<Map<String, Object>> details, boolean reverse) {
        if (outboundNo == null) {
            return;
        }
        Map<String, Object> out = db.one("SELECT source_bill FROM wm_bill WHERE bill_no=?", outboundNo);
        if (out == null || out.get("sourceBill") == null) {
            return;
        }
        for (Map<String, Object> line : details) {
            Map<String, Object> src = db.one("SELECT * FROM sd_order_d WHERE bill_no=? AND material_code=? ORDER BY line_no LIMIT 1", out.get("sourceBill"), line.get("materialCode"));
            if (src == null) {
                continue;
            }
            BigDecimal qty = Vals.dec(line.get("qty"));
            if (reverse) {
                db.update("UPDATE sd_order_d SET returned_qty=returned_qty-? WHERE id=? AND returned_qty>=?", qty, Long.valueOf(String.valueOf(src.get("id"))), qty);
            } else {
                db.update("UPDATE sd_order_d SET returned_qty=returned_qty+? WHERE id=?", qty, Long.valueOf(String.valueOf(src.get("id"))));
            }
        }
    }

    private void addInbound(String mo, List<Map<String, Object>> details, boolean reverse) {
        if (mo == null) {
            return;
        }
        BigDecimal qty = BigDecimal.ZERO;
        for (Map<String, Object> line : details) {
            qty = qty.add(Vals.dec(line.get("qty")));
        }
        if (reverse) {
            db.update("UPDATE pr_order SET inbound_qty=inbound_qty-? WHERE bill_no=? AND inbound_qty>=?", qty, mo, qty);
        } else {
            Map<String, Object> order = db.one("SELECT finished_qty, inbound_qty FROM pr_order WHERE bill_no=?", mo);
            if (order == null) {
                throw BizException.of(10001, "生产订单不存在：" + mo);
            }
            BigDecimal remain = Vals.dec(order.get("finishedQty")).subtract(Vals.dec(order.get("inboundQty")));
            if (qty.compareTo(remain) > 0) {
                throw BizException.of(30012, "入库数量不得超过报工累计合格数，当前还可入库 " + remain.setScale(4, RoundingMode.HALF_UP).toPlainString());
            }
            db.update("UPDATE pr_order SET inbound_qty=inbound_qty+? WHERE bill_no=?", qty, mo);
        }
    }

    private void assertArOpen(String billNo) {
        Map<String, Object> row = db.one("SELECT settled_amount, status FROM fi_ar_ap WHERE source_bill=? AND status='OPEN'", billNo);
        if (row != null && Vals.dec(row.get("settledAmount")).signum() > 0) {
            throw BizException.of(30008, "往来记录已核销，不能反审核");
        }
    }

    private int accountDaysSupplier(String code) {
        Map<String, Object> row = support.mustSupplier(code);
        return Vals.integer(row.get("accountDays"));
    }

    private int accountDaysCustomer(String code) {
        Map<String, Object> row = support.mustCustomer(code);
        return Vals.integer(row.get("accountDays"));
    }

    private Map<String, Object> actionResult(String billNo, boolean stockChanged, int rows) {
        Map<String, Object> bill = db.one("SELECT bill_no, status FROM wm_bill WHERE bill_no=?", billNo);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("billNo", billNo);
        data.put("status", bill.get("status"));
        data.put("stockChanged", stockChanged);
        data.put("ledgerRows", rows);
        return data;
    }

    public static String prefix(String type) {
        return switch (type) {
            case "WI" -> "RKWI";
            case "PI" -> "RKPI";
            case "RI" -> "RKRI";
            case "WO" -> "CKWO";
            case "MI" -> "CKMI";
            case "TF" -> "DB";
            case "PD" -> "PD";
            default -> throw BizException.of(10001, "未知出入库类型 " + type);
        };
    }

    public static String blankBatch(String batch) {
        return batch == null || batch.isBlank() ? "-" : batch;
    }

    private static String emptyToNull(String v) {
        return v == null || v.isBlank() ? null : v;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static BigDecimal scale4(BigDecimal v) {
        return v.setScale(4, RoundingMode.HALF_UP);
    }

    private static String shortage(String material, String warehouse, String batch, BigDecimal avail, BigDecimal need) {
        String where = warehouse + (batch == null || batch.isBlank() || "-".equals(batch) ? "" : " 批号 " + batch);
        return "物料 " + material + " 在 " + where + " 可用量 " + avail.setScale(4, RoundingMode.HALF_UP).toPlainString()
                + "，本次申请 " + need.setScale(4, RoundingMode.HALF_UP).toPlainString() + "，库存不足";
    }
}
