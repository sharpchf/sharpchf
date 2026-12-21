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
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class QcSvc {
    private final Db db;
    private final SupportSvc support;
    private final StockSvc stock;

    public QcSvc(Db db, SupportSvc support, @Lazy StockSvc stock) {
        this.db = db;
        this.support = support;
        this.stock = stock;
    }

    @Transactional
    public String createLinked(String type, String sourceBill, String material, String batch, BigDecimal qty) {
        return insert(type, sourceBill, material, batch, qty, Auth.optional() == null ? "system" : Auth.get().account);
    }

    @Transactional
    public String create(Map<String, Object> body) {
        Auth.require("QC");
        String type = Vals.req(body, "inspectType", "检验类型");
        if (!List.of("IQ", "PQ", "SK", "RT", "OQ").contains(type)) {
            throw BizException.of(10001, "检验类型不正确");
        }
        String material = Vals.req(body, "materialCode", "物料");
        support.mustMaterial(material);
        return insert(type, Vals.str(body, "sourceBill"), material, Vals.str(body, "batchNo"),
                body.get("qty") == null ? null : Vals.qty(body.get("qty"), "数量"), Auth.get().account);
    }

    private String insert(String type, String sourceBill, String material, String batch, BigDecimal qty, String user) {
        List<Map<String, Object>> std = standards(material);
        if (std.isEmpty()) {
            throw BizException.of(10001, "物料 " + material + " 缺少检验标准，不允许提交检验单");
        }
        String billNo = support.nextNo("JY" + type);
        db.update("""
                INSERT INTO qc_inspection(id, bill_no, inspect_type, source_bill, material_code, batch_no, qty, conclusion, authorized, status, created_by, created_at, version, deleted)
                VALUES (?,?,?,?,?,?,?,'PENDING',FALSE,'SUBMITTED',?,?,1,FALSE)
                """, Ids.next(), billNo, type, sourceBill, material, batch, qty, user, support.ts());
        int line = 1;
        for (Map<String, Object> item : std) {
            db.update("""
                    INSERT INTO qc_inspection_d(id, bill_no, line_no, item_name, sample_rule, judge_std)
                    VALUES (?,?,?,?,?,?)
                    """, Ids.next(), billNo, line++, item.get("itemName"), item.get("sampleRule"), item.get("judgeStd"));
        }
        support.openFlow("QC", billNo, "待检验 " + billNo);
        support.log("质量", "新建检验", billNo, type, sourceBill);
        return billNo;
    }

    private List<Map<String, Object>> standards(String material) {
        List<Map<String, Object>> own = db.list("""
                SELECT * FROM qc_standard WHERE status='ENABLED' AND material_code=?
                  AND (valid_from IS NULL OR valid_from<=?) AND (valid_to IS NULL OR valid_to>=?)
                """, material, java.sql.Date.valueOf(Vals.today()), java.sql.Date.valueOf(Vals.today()));
        if (!own.isEmpty()) {
            return own;
        }
        Map<String, Object> mat = support.mustMaterial(material);
        return db.list("""
                SELECT * FROM qc_standard WHERE status='ENABLED' AND material_code IS NULL AND category=?
                  AND (valid_from IS NULL OR valid_from<=?) AND (valid_to IS NULL OR valid_to>=?)
                """, mat.get("category"), java.sql.Date.valueOf(Vals.today()), java.sql.Date.valueOf(Vals.today()));
    }

    @Transactional
    public void authorize(String billNo, String reason) {
        Auth.requireOverride(reason);
        Map<String, Object> bill = must(billNo);
        if (!"PENDING".equals(bill.get("conclusion"))) {
            throw BizException.of(30003, "检验单已判定，不能再授权");
        }
        db.update("UPDATE qc_inspection SET authorized=TRUE, reason=? WHERE bill_no=?", reason, billNo);
        support.log("质量", "让步授权", billNo, null, reason);
    }

    @Transactional
    public Map<String, Object> conclude(String billNo, Map<String, Object> body) {
        Auth.require("QC");
        Map<String, Object> bill = must(billNo);
        if (!"PENDING".equals(bill.get("conclusion"))) {
            throw BizException.of(30003, "检验单已判定，不能修改结论，请作废后重开");
        }
        String conclusion = Vals.req(body, "conclusion", "判定结论");
        if (!List.of("PASS", "CONCESSION", "REJECT").contains(conclusion)) {
            throw BizException.of(10001, "结论只能是合格、让步接收或退货");
        }
        String reason = Vals.str(body, "reason");
        if ("CONCESSION".equals(conclusion)) {
            if (!SupportSvc.flag(bill.get("authorized"))) {
                throw BizException.of(20002, "让步接收须先由系统管理员授权");
            }
            if (reason == null) {
                reason = Vals.text(bill.get("reason"));
            }
        }
        if ("REJECT".equals(conclusion) && reason == null) {
            throw BizException.of(10001, "退货或不合格必须填写原因");
        }
        Object items = body.get("items");
        if (items instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> map) {
                    int line = Vals.integer(map.get("lineNo"));
                    db.update("UPDATE qc_inspection_d SET measured_value=?, result_flag=? WHERE bill_no=? AND line_no=?",
                            map.get("measured"), map.get("result"), billNo, line);
                }
            }
        }
        db.update("UPDATE qc_inspection SET conclusion=?, reason=?, status='AUDITED', judged_by=?, judged_at=?, version=version+1 WHERE bill_no=?",
                conclusion, reason, Auth.get().account, support.ts(), billNo);
        String batch = Vals.text(bill.get("batchNo"));
        String material = String.valueOf(bill.get("materialCode"));
        if ("SK".equals(bill.get("inspectType")) && batch != null) {
            stock.setBatchStatus(material, batch, "PASS".equals(conclusion) || "CONCESSION".equals(conclusion) ? "AVAILABLE" : "HOLD", billNo);
        }
        if ("OQ".equals(bill.get("inspectType")) && "REJECT".equals(conclusion)) {
            support.tell(Vals.text(bill.get("createdBy")), "发货检验不合格", billNo + " 已判定退货，对应出库应停止");
        }
        support.doneTodos("QC", billNo);
        support.log("质量", "判定", billNo, "PENDING", conclusion);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("billNo", billNo);
        data.put("conclusion", conclusion);
        data.put("status", "AUDITED");
        return data;
    }

    @Transactional
    public void voidInspection(String billNo, String reason) {
        Auth.require("QC");
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "作废原因不能为空");
        }
        must(billNo);
        db.update("UPDATE qc_inspection SET status='VOIDED', reason=?, version=version+1 WHERE bill_no=?", reason, billNo);
        support.doneTodos("QC", billNo);
        support.log("质量", "作废", billNo, null, reason);
    }

    public Map<String, Object> trace(String batchNo, String serialNo) {
        if ((batchNo == null || batchNo.isBlank()) && (serialNo == null || serialNo.isBlank())) {
            throw BizException.of(10001, "请提供批号或序列号");
        }
        StringBuilder sql = new StringBuilder("SELECT * FROM wm_batch_flow WHERE 1=1");
        List<Object> args = new java.util.ArrayList<>();
        if (batchNo != null && !batchNo.isBlank()) {
            sql.append(" AND batch_no=?");
            args.add(batchNo);
        }
        if (serialNo != null && !serialNo.isBlank()) {
            sql.append(" AND (serial_no=? OR batch_no=?)");
            args.add(serialNo);
            args.add(serialNo);
        }
        sql.append(" ORDER BY occurred_at, id");
        List<Map<String, Object>> flow = db.list(sql.toString(), args.toArray());
        for (Map<String, Object> row : flow) {
            if ("OUT".equals(row.get("direction")) && (row.get("destBill") == null || String.valueOf(row.get("destBill")).isBlank())) {
                row.put("breakpointFlag", true);
                row.put("remark", row.get("remark") == null ? "链路断点：出库未记录去向" : row.get("remark"));
            }
        }
        List<Map<String, Object>> inspections = db.list("""
                SELECT * FROM qc_inspection WHERE deleted=FALSE AND (batch_no=? OR (? IS NOT NULL AND batch_no=?))
                ORDER BY created_at
                """, batchNo, serialNo, serialNo);
        Map<String, Object> serial = serialNo == null ? null : db.one("SELECT * FROM wm_serial WHERE serial_no=?", serialNo);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("batchNo", batchNo);
        data.put("serialNo", serialNo);
        data.put("flow", flow);
        data.put("inspections", inspections);
        data.put("serial", serial);
        data.put("complete", flow.stream().noneMatch(r -> Boolean.TRUE.equals(r.get("breakpointFlag")) || SupportSvc.flag(r.get("breakpointFlag"))));
        return data;
    }

    public Map<String, Object> must(String billNo) {
        Map<String, Object> bill = db.one("SELECT * FROM qc_inspection WHERE bill_no=? AND deleted=FALSE", billNo);
        if (bill == null) {
            throw BizException.of(10001, "检验单不存在：" + billNo);
        }
        return bill;
    }
}
