package com.sharpchf.idc.svc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.Document;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.Ids;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BarcodeSvc {
    private final Db db;
    private final SupportSvc support;
    private final RateLimiter limiter;
    private final ObjectMapper json = new ObjectMapper();
    private final Path dir;

    public BarcodeSvc(Db db, SupportSvc support, RateLimiter limiter, @Value("${idc.file-dir}") String fileDir) {
        this.db = db;
        this.support = support;
        this.limiter = limiter;
        this.dir = Path.of(fileDir, "label");
    }

    public Map<String, Object> scan(String codeValue, String scene) {
        limiter.hit("scan");
        if (codeValue == null || codeValue.isBlank() || codeValue.length() > 128) {
            throw BizException.of(10001, "码值不能为空且长度不超过 128");
        }
        if (!"PROCESS".equals(scene) && !"STOCK".equals(scene)) {
            throw BizException.of(10001, "场景只能是 PROCESS 或 STOCK");
        }
        String normalized = codeValue.startsWith("OP|") ? "PROCESS|" + codeValue.substring(3) : codeValue;
        Map<String, Object> label = db.one("SELECT * FROM bc_label WHERE code_value=? OR code_value=?", codeValue, normalized);
        if (label == null || "VOID".equals(label.get("status"))) {
            throw BizException.of(30006, "码值无效、已作废或与场景不符");
        }
        if (!scene.equals(label.get("labelType"))) {
            throw BizException.of(30006, "码值无效、已作废或与场景不符");
        }
        Map<String, Object> biz;
        try {
            biz = json.readValue(String.valueOf(label.get("bizJson")), Map.class);
        } catch (Exception ex) {
            throw BizException.of(30006, "码值无效、已作废或与场景不符");
        }
        if ("PROCESS".equals(scene)) {
            Map<String, Object> op = db.one("SELECT op_no FROM pr_order_op WHERE bill_no=? AND op_no=?", biz.get("productionOrderNo"), biz.get("opNo"));
            if (op == null) {
                throw BizException.of(30011, "工序不存在或不属于该订单");
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("labelId", String.valueOf(label.get("id")));
        data.put("labelType", label.get("labelType"));
        data.put("bizObject", biz);
        data.put("allowedActions", "PROCESS".equals(scene) ? List.of("REPORT", "QUERY") : List.of("STOCK", "QUERY"));
        return data;
    }

    @Transactional
    public Map<String, Object> print(String orderNo, String opNo, int copies) {
        Auth.require("PRODUCER", "WAREHOUSE", "WH_LEAD");
        if (copies < 1 || copies > 500) {
            throw BizException.of(10001, "打印数量须在 1 到 500 之间");
        }
        Map<String, Object> order = db.one("SELECT * FROM pr_order WHERE bill_no=? AND deleted=FALSE", orderNo);
        Map<String, Object> op = db.one("SELECT * FROM pr_order_op WHERE bill_no=? AND op_no=?", orderNo, opNo);
        if (order == null || op == null) {
            throw BizException.of(30011, "工序不存在或不属于该订单");
        }
        Map<String, Object> existing = db.one("SELECT * FROM bc_label WHERE order_no=? AND op_no=? AND status='ACTIVE' ORDER BY id LIMIT 1", orderNo, opNo);
        if (existing != null && existing.get("filePath") != null && Files.exists(Path.of(String.valueOf(existing.get("filePath"))))) {
            db.update("UPDATE bc_label SET print_count=print_count+1 WHERE order_no=? AND op_no=?", orderNo, opNo);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("fileUrl", urlOf(String.valueOf(existing.get("filePath"))));
            data.put("labelCount", copies);
            return data;
        }
        String code = "PROCESS|" + orderNo + "|" + opNo + "|0001";
        Map<String, Object> biz = new LinkedHashMap<>();
        biz.put("type", "OP");
        biz.put("productionOrderNo", orderNo);
        biz.put("opNo", opNo);
        String bizJson;
        try {
            bizJson = json.writeValueAsString(biz);
        } catch (Exception ex) {
            throw BizException.of(50001, "系统内部异常，请携带追踪号联系管理员");
        }
        try {
            Files.createDirectories(dir);
        } catch (Exception ex) {
            throw BizException.of(50001, "系统内部异常，请携带追踪号联系管理员");
        }
        String fileName = support.nextNo("LB") + ".pdf";
        Path file = dir.resolve(fileName);
        try {
            writePdf(file, code, order, op, copies);
        } catch (Exception ex) {
            throw BizException.of(50001, "标签文件生成失败");
        }
        db.update("""
                INSERT INTO bc_label(id, code_value, label_type, biz_json, status, print_count, order_no, op_no, file_path, created_at)
                VALUES (?,?,?,?, 'ACTIVE',1,?,?,?,?)
                """, Ids.next(), code, "PROCESS", bizJson, orderNo, opNo, file.toString(), support.ts());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileUrl", "/files/label/" + fileName);
        data.put("labelCount", copies);
        data.put("codeValue", code);
        return data;
    }

    private void writePdf(Path file, String code, Map<String, Object> order, Map<String, Object> op, int copies) throws Exception {
        BufferedImage qr = toImage(new QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 180, 180));
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(qr, "png", png);
        Document doc = new Document(PageSize.A6);
        PdfWriter.getInstance(doc, Files.newOutputStream(file));
        doc.open();
        Image image = Image.getInstance(png.toByteArray());
        Map<String, Object> mat = db.one("SELECT name, spec FROM md_material WHERE code=?", order.get("productCode"));
        for (int i = 0; i < copies; i++) {
            if (i > 0) {
                doc.newPage();
            }
            doc.add(image);
            doc.add(new Paragraph("CODE " + code));
            doc.add(new Paragraph("ORDER " + order.get("billNo")));
            doc.add(new Paragraph("OP " + op.get("opNo") + " " + op.get("opName")));
            doc.add(new Paragraph("PLAN " + op.get("planQty")));
            if (mat != null) {
                doc.add(new Paragraph("MAT " + order.get("productCode") + " " + mat.get("name") + " " + mat.get("spec")));
            }
        }
        doc.close();
    }

    private static BufferedImage toImage(com.google.zxing.common.BitMatrix matrix) {
        int w = matrix.getWidth();
        int h = matrix.getHeight();
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
            }
        }
        return image;
    }

    private String urlOf(String path) {
        String name = Path.of(path).getFileName().toString();
        return "/files/label/" + name;
    }
}
