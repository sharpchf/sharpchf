package com.sharpchf.idc.svc;

import com.alibaba.excel.EasyExcel;
import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class ReportSvc {
    private final Db db;
    private final SupportSvc support;
    private final Path dir;
    private final ExecutorService pool = Executors.newSingleThreadExecutor();

    public ReportSvc(Db db, SupportSvc support, @Value("${idc.file-dir}") String fileDir) {
        this.db = db;
        this.support = support;
        this.dir = Path.of(fileDir, "export");
    }

    public Map<String, Object> summary(LocalDate from, LocalDate to, String warehouse, String material, int pageNum, int pageSize) {
        if (from == null || to == null) {
            throw BizException.of(10003, "列表查询须携带期间或组织条件");
        }
        if (from.isAfter(to) || ChronoUnit.MONTHS.between(from, to) > 12) {
            throw BizException.of(10001, "期间跨度不能超过 12 个月");
        }
        List<Map<String, Object>> all = computeSummary(from, to, warehouse, material);
        int fromIdx = Math.min((pageNum - 1) * pageSize, all.size());
        int toIdx = Math.min(fromIdx + pageSize, all.size());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", all.size());
        data.put("pageNum", pageNum);
        data.put("pageSize", pageSize);
        data.put("list", all.subList(fromIdx, toIdx));
        return data;
    }

    public List<Map<String, Object>> computeSummary(LocalDate from, LocalDate to, String warehouse, String material) {
        java.sql.Timestamp start = java.sql.Timestamp.valueOf(from.atStartOfDay());
        java.sql.Timestamp end = java.sql.Timestamp.valueOf(to.plusDays(1).atStartOfDay());
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (warehouse != null && !warehouse.isBlank()) {
            where.append(" AND warehouse_code=?");
            args.add(warehouse);
        }
        if (material != null && !material.isBlank()) {
            where.append(" AND material_code=?");
            args.add(material);
        }
        List<Object> movArgs = new ArrayList<>();
        movArgs.add(start);
        movArgs.add(start);
        movArgs.add(start);
        movArgs.add(end);
        movArgs.add(start);
        movArgs.add(end);
        movArgs.addAll(args);
        List<Map<String, Object>> mov = db.list("""
                SELECT material_code, warehouse_code,
                       SUM(CASE WHEN occurred_at < ? AND direction='IN' THEN qty WHEN occurred_at < ? AND direction='OUT' THEN -qty ELSE 0 END) begin_qty,
                       SUM(CASE WHEN occurred_at >= ? AND occurred_at < ? AND direction='IN' THEN qty ELSE 0 END) in_qty,
                       SUM(CASE WHEN occurred_at >= ? AND occurred_at < ? AND direction='OUT' THEN qty ELSE 0 END) out_qty
                FROM wm_ledger
                """ + where + " GROUP BY material_code, warehouse_code ORDER BY material_code, warehouse_code", movArgs.toArray());
        List<Object> amtArgs = new ArrayList<>();
        amtArgs.add(end);
        amtArgs.addAll(args);
        List<Map<String, Object>> amts = db.list("""
                SELECT material_code, warehouse_code, SUM(balance_amount) end_amount FROM (
                    SELECT material_code, warehouse_code, balance_amount,
                           ROW_NUMBER() OVER (PARTITION BY material_code, warehouse_code, batch_no ORDER BY occurred_at DESC, id DESC) rn
                    FROM wm_ledger WHERE occurred_at < ?
                """ + where.toString().replace(" WHERE 1=1", "") + """
                ) t WHERE rn=1 GROUP BY material_code, warehouse_code
                """, amtArgs.toArray());
        Map<String, BigDecimal> amountMap = new LinkedHashMap<>();
        for (Map<String, Object> row : amts) {
            amountMap.put(row.get("materialCode") + "|" + row.get("warehouseCode"), Vals.dec(row.get("endAmount")));
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> row : mov) {
            BigDecimal begin = Vals.dec(row.get("beginQty")).setScale(4, RoundingMode.HALF_UP);
            BigDecimal in = Vals.dec(row.get("inQty")).setScale(4, RoundingMode.HALF_UP);
            BigDecimal out = Vals.dec(row.get("outQty")).setScale(4, RoundingMode.HALF_UP);
            if (begin.signum() == 0 && in.signum() == 0 && out.signum() == 0) {
                continue;
            }
            Map<String, Object> mat = db.one("SELECT name, spec, unit_code FROM md_material WHERE code=?", row.get("materialCode"));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("periodFrom", from.toString());
            item.put("periodTo", to.toString());
            item.put("materialCode", row.get("materialCode"));
            item.put("materialName", mat == null ? null : mat.get("name"));
            item.put("spec", mat == null ? null : mat.get("spec"));
            item.put("unitCode", mat == null ? null : mat.get("unitCode"));
            item.put("warehouseCode", row.get("warehouseCode"));
            item.put("beginQty", begin);
            item.put("inQty", in);
            item.put("outQty", out);
            item.put("endQty", begin.add(in).subtract(out).setScale(4, RoundingMode.HALF_UP));
            item.put("endAmount", amountMap.getOrDefault(row.get("materialCode") + "|" + row.get("warehouseCode"), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
            list.add(item);
        }
        return list;
    }

    public Map<String, Object> exportStock(LocalDate from, LocalDate to, String warehouse, String material) {
        Auth.require("FINANCE", "WAREHOUSE", "WH_LEAD");
        List<Map<String, Object>> rows = computeSummary(from, to, warehouse, material);
        if (rows.size() > 50000) {
            throw BizException.of(50003, "导出超过 5 万行，请缩小期间");
        }
        return async("STOCK", () -> {
            List<List<String>> head = List.of(List.of("期间"), List.of("物料编码"), List.of("物料名称"), List.of("规格"), List.of("仓库"), List.of("计量单位"),
                    List.of("期初数量"), List.of("入库数量"), List.of("出库数量"), List.of("期末数量"), List.of("期末金额"));
            List<List<Object>> data = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                data.add(List.of(row.get("periodFrom") + "~" + row.get("periodTo"), row.get("materialCode"), nz(row.get("materialName")), nz(row.get("spec")),
                        row.get("warehouseCode"), nz(row.get("unitCode")), dec(row.get("beginQty")), dec(row.get("inQty")), dec(row.get("outQty")), dec(row.get("endQty")), dec(row.get("endAmount"))));
            }
            return write("stock", head, data);
        }, rows.size());
    }

    public Map<String, Object> exportAr(LocalDate from, LocalDate to) {
        Auth.require("FINANCE");
        if (from == null || to == null) {
            throw BizException.of(10003, "列表查询须携带期间或组织条件");
        }
        List<Map<String, Object>> rows = db.list("""
                SELECT a.*, COALESCE(c.name, s.name) partner_name
                FROM fi_ar_ap a
                LEFT JOIN md_customer c ON c.code=a.partner_code
                LEFT JOIN md_supplier s ON s.code=a.partner_code
                WHERE a.status<>'VOID' AND a.bill_date>=? AND a.bill_date<=?
                ORDER BY a.partner_code, a.due_date
                """, java.sql.Date.valueOf(from), java.sql.Date.valueOf(to));
        if (rows.size() > 50000) {
            throw BizException.of(50003, "导出超过 5 万行，请缩小期间");
        }
        return async("ARAP", () -> {
            List<List<String>> head = List.of(List.of("期间"), List.of("往来单位编码"), List.of("往来单位名称"), List.of("方向"), List.of("单据号"), List.of("单据日期"),
                    List.of("金额"), List.of("已核销"), List.of("未核销"), List.of("到期日"));
            List<List<Object>> data = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                BigDecimal amt = Vals.dec(row.get("amount"));
                BigDecimal settled = Vals.dec(row.get("settledAmount"));
                data.add(List.of(from + "~" + to, row.get("partnerCode"), nz(row.get("partnerName")), row.get("direction"), row.get("sourceBill"),
                        row.get("billDate"), amt, settled, amt.subtract(settled), row.get("dueDate")));
            }
            return write("ar-ap", head, data);
        }, rows.size());
    }

    public Map<String, Object> task(String taskId) {
        Map<String, Object> row = db.one("SELECT * FROM sys_task WHERE task_id=?", taskId);
        if (row == null) {
            throw BizException.of(10001, "任务不存在");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", taskId);
        data.put("status", row.get("status"));
        if ("SUCCESS".equals(row.get("status"))) {
            data.put("result", Map.of("fileUrl", row.get("filePath"), "rowCount", row.get("rowCount")));
        } else if ("FAILED".equals(row.get("status"))) {
            data.put("result", Map.of("message", row.get("errorMsg")));
        }
        return data;
    }

    private Map<String, Object> async(String type, IOWork work, int rows) {
        String taskId = "T" + Vals.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + (System.nanoTime() % 1000);
        db.update("INSERT INTO sys_task(task_id, task_type, status, row_count, created_by, created_at) VALUES (?,?, 'RUNNING', ?, ?, ?)",
                taskId, type, rows, Auth.get().account, support.ts());
        pool.submit(() -> {
            try {
                String url = work.run();
                db.update("UPDATE sys_task SET status='SUCCESS', file_path=?, finished_at=? WHERE task_id=?", url, support.ts(), taskId);
            } catch (Exception ex) {
                db.update("UPDATE sys_task SET status='FAILED', error_msg=?, finished_at=? WHERE task_id=?",
                        ex.getMessage() == null ? "导出失败" : ex.getMessage(), support.ts(), taskId);
            }
        });
        return Map.of("taskId", taskId, "status", "RUNNING");
    }

    private String write(String name, List<List<String>> head, List<List<Object>> data) throws Exception {
        Files.createDirectories(dir);
        String file = name + "-" + Ids.next() + ".xlsx";
        EasyExcel.write(dir.resolve(file).toFile()).head(head).sheet("data").doWrite(data);
        return "/files/export/" + file;
    }

    private static String nz(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static BigDecimal dec(Object v) {
        return Vals.dec(v);
    }

    @FunctionalInterface
    interface IOWork {
        String run() throws Exception;
    }
}
