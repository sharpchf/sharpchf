package com.sharpchf.idc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChainIT {
    @Autowired
    TestRestTemplate http;
    @Autowired
    ObjectMapper json;

    @Test
    void purchaseSalesProductionAndLedger() throws Exception {
        String buyer = token("buyer");
        String admin = token("admin");
        String seller = token("seller");
        String wh = token("whlead");
        String qc = token("qc01");
        String planner = token("planner");
        String worker = token("worker");
        String acct = token("acct");

        JsonNode denied = call("POST", "/api/pu/order", seller, Map.of(
                "supplierCode", "GYS0001", "orderDate", "2026-12-21", "deliveryDate", "2026-12-28",
                "items", List.of(Map.of("materialCode", "WL0001", "qty", "1", "price", "10"))));
        assertEquals(20002, denied.get("code").asInt());

        JsonNode over = call("POST", "/api/pu/order", buyer, Map.of(
                "supplierCode", "GYS0001", "orderDate", "2026-12-21", "deliveryDate", "2026-12-28",
                "items", List.of(Map.of("materialCode", "WL0001", "qty", "10", "price", "12"))));
        assertEquals(30004, over.get("code").asInt());

        JsonNode po = call("POST", "/api/pu/order", buyer, Map.of(
                "supplierCode", "GYS0001", "orderDate", "2026-12-21", "deliveryDate", "2026-12-28",
                "items", List.of(Map.of("materialCode", "WL0001", "qty", "10", "price", "10"))));
        assertEquals(0, po.get("code").asInt(), po.toString());
        String poNo = po.get("data").get("orderNo").asText();
        assertEquals(0, call("POST", "/api/sdp/bill/action", buyer, Map.of("billType", "PO", "billNo", poNo, "action", "SUBMIT")).get("code").asInt());
        assertEquals(0, call("POST", "/api/sdp/bill/action", admin, Map.of("billType", "PO", "billNo", poNo, "action", "AUDIT")).get("code").asInt());
        JsonNode arrival = call("POST", "/api/pu/arrival", buyer, Map.of("poNo", poNo, "items", List.of(Map.of("lineNo", 1, "qty", "10", "batchNo", "RM-C"))));
        assertEquals(0, arrival.get("code").asInt(), arrival.toString());
        String wi = arrival.get("data").get("inboundBillNo").asText();
        JsonNode iqc = call("GET", "/api/qc/inspection?orgCode=HQ&inspectType=IQ", qc, null);
        String iqcNo = null;
        for (JsonNode row : iqc.get("data")) {
            if (wi.equals(row.get("sourceBill").asText())) {
                iqcNo = row.get("billNo").asText();
            }
        }
        assertTrue(iqcNo != null);
        assertEquals(0, call("POST", "/api/qc/inspection/" + iqcNo + "/conclusion", qc, Map.of("conclusion", "PASS", "items", List.of(Map.of("lineNo", 1, "measured", "ok", "result", "PASS")))).get("code").asInt());
        assertEquals(0, call("POST", "/api/sdp/bill/action", wh, Map.of("billType", "WI", "billNo", wi, "action", "SUBMIT")).get("code").asInt());
        JsonNode audited = call("POST", "/api/wm/bill/" + wi + "/audit", wh, Map.of());
        assertEquals(0, audited.get("code").asInt(), audited.toString());
        JsonNode ap = call("GET", "/api/fi/arap?orgCode=HQ&direction=AP&partnerCode=GYS0001", acct, null);
        assertTrue(ap.get("data").size() > 0);

        JsonNode so = call("POST", "/api/sd/order", seller, Map.of(
                "customerCode", "KH0001", "orderDate", "2026-12-21", "deliveryDate", "2026-12-30",
                "items", List.of(Map.of("materialCode", "WL0003", "qty", "2", "price", "100"))));
        assertEquals(0, so.get("code").asInt(), so.toString());
        String soNo = so.get("data").get("orderNo").asText();
        assertEquals(0, call("POST", "/api/sdp/bill/action", seller, Map.of("billType", "SO", "billNo", soNo, "action", "SUBMIT")).get("code").asInt());
        assertEquals(0, call("POST", "/api/sdp/bill/action", admin, Map.of("billType", "SO", "billNo", soNo, "action", "AUDIT")).get("code").asInt());
        JsonNode wo = call("POST", "/api/sd/order/" + soNo + "/outbound", seller, Map.of("items", List.of(Map.of("lineNo", 1, "qty", "2", "serials", List.of("SN0001", "SN0002")))));
        assertEquals(0, wo.get("code").asInt(), wo.toString());
        String woNo = wo.get("data").get("billNo").asText();
        assertEquals(0, call("POST", "/api/sdp/bill/action", wh, Map.of("billType", "WO", "billNo", woNo, "action", "SUBMIT")).get("code").asInt());
        JsonNode woAudit = call("POST", "/api/wm/bill/" + woNo + "/audit", wh, Map.of());
        assertEquals(0, woAudit.get("code").asInt(), woAudit.toString());

        JsonNode mo = call("POST", "/api/pr/order", planner, Map.of(
                "productCode", "WL0003", "qty", "2", "startDate", "2026-12-21", "endDate", "2026-12-25", "sourceType", "MANUAL",
                "ops", List.of(Map.of("opNo", "10", "opName", "装配"), Map.of("opNo", "20", "opName", "检验"))));
        assertEquals(0, mo.get("code").asInt(), mo.toString());
        String moNo = mo.get("data").get("orderNo").asText();
        assertEquals(0, call("POST", "/api/sdp/bill/action", planner, Map.of("billType", "MO", "billNo", moNo, "action", "SUBMIT")).get("code").asInt());
        assertEquals(0, call("POST", "/api/sdp/bill/action", admin, Map.of("billType", "MO", "billNo", moNo, "action", "AUDIT")).get("code").asInt());
        JsonNode mi = call("POST", "/api/pr/order/" + moNo + "/issue", planner, Map.of());
        assertEquals(0, mi.get("code").asInt(), mi.toString());
        String miNo = mi.get("data").get("billNo").asText();
        assertEquals(0, call("POST", "/api/sdp/bill/action", wh, Map.of("billType", "MI", "billNo", miNo, "action", "SUBMIT")).get("code").asInt());
        JsonNode miAudit = call("POST", "/api/wm/bill/" + miNo + "/audit", wh, Map.of());
        assertEquals(0, miAudit.get("code").asInt(), miAudit.toString());
        JsonNode label = call("POST", "/api/bc/label/print", planner, Map.of("productionOrderNo", moNo, "opNo", "10", "copies", 1));
        assertEquals(0, label.get("code").asInt(), label.toString());
        String code = label.get("data").get("codeValue").asText();
        JsonNode scan = call("POST", "/api/bc/scan", worker, Map.of("codeValue", code, "scene", "PROCESS"));
        assertEquals(0, scan.get("code").asInt(), scan.toString());
        JsonNode rep = call("POST", "/api/pr/work-report", worker, Map.of(
                "productionOrderNo", moNo, "opNo", "10", "goodQty", "2", "badQty", "0", "workHours", "1.50",
                "reportMode", "SCAN", "source", "SITE"));
        assertEquals(0, rep.get("code").asInt(), rep.toString());
        JsonNode tooMuch = call("POST", "/api/pr/work-report", worker, Map.of(
                "productionOrderNo", moNo, "opNo", "10", "goodQty", "1", "badQty", "0", "reportMode", "MANUAL", "source", "SITE"));
        assertEquals(30005, tooMuch.get("code").asInt(), tooMuch.toString());
        assertEquals(0, call("POST", "/api/pr/work-report", worker, Map.of(
                "productionOrderNo", moNo, "opNo", "20", "goodQty", "2", "badQty", "0", "reportMode", "MANUAL", "source", "SITE")).get("code").asInt());
        JsonNode pi = call("POST", "/api/pr/order/" + moNo + "/inbound", planner, Map.of("qty", "2", "batchNo", "FG-B", "serials", List.of("SN1001", "SN1002")));
        assertEquals(0, pi.get("code").asInt(), pi.toString());
        String piNo = pi.get("data").get("billNo").asText();
        JsonNode pqcList = call("GET", "/api/qc/inspection?orgCode=HQ&inspectType=PQ", qc, null);
        String pqc = null;
        for (JsonNode row : pqcList.get("data")) {
            if (moNo.equals(row.get("sourceBill").asText())) {
                pqc = row.get("billNo").asText();
            }
        }
        assertTrue(pqc != null);
        assertEquals(0, call("POST", "/api/qc/inspection/" + pqc + "/conclusion", qc, Map.of("conclusion", "PASS")).get("code").asInt());
        assertEquals(0, call("POST", "/api/sdp/bill/action", wh, Map.of("billType", "PI", "billNo", piNo, "action", "SUBMIT")).get("code").asInt());
        JsonNode piAudit = call("POST", "/api/wm/bill/" + piNo + "/audit", wh, Map.of());
        assertEquals(0, piAudit.get("code").asInt(), piAudit.toString());

        JsonNode summary = call("GET", "/api/wm/summary?periodFrom=2026-12-01&periodTo=2026-12-31&materialCode=WL0003", acct, null);
        assertEquals(0, summary.get("code").asInt(), summary.toString());
        assertTrue(summary.get("data").get("total").asInt() >= 1);
        JsonNode trace = call("GET", "/api/qc/trace?batchNo=FG-A", qc, null);
        assertEquals(0, trace.get("code").asInt());
        assertTrue(trace.get("data").get("flow").size() > 0);

        JsonNode pay = call("POST", "/api/fi/payment", acct, Map.of("direction", "IN", "partnerCode", "KH0001", "amount", "226.00", "payDate", "2026-12-21", "settleMethod", "CASH"));
        assertEquals(0, pay.get("code").asInt(), pay.toString());
        String payNo = pay.get("data").get("billNo").asText();
        assertEquals(0, call("POST", "/api/fi/payment/" + payNo + "/action", acct, Map.of("action", "SUBMIT")).get("code").asInt());
        assertEquals(0, call("POST", "/api/fi/payment/" + payNo + "/action", acct, Map.of("action", "AUDIT")).get("code").asInt());
        JsonNode second = call("POST", "/api/fi/payment/" + payNo + "/action", admin, Map.of("action", "AUDIT"));
        assertEquals(0, second.get("code").asInt(), second.toString());
        JsonNode settled = call("POST", "/api/fi/settlement/auto", acct, Map.of("paymentNo", payNo));
        assertEquals(0, settled.get("code").asInt(), settled.toString());
        JsonNode aging = call("GET", "/api/fi/aging?statDate=2026-12-21&direction=AP", acct, null);
        assertEquals(0, aging.get("code").asInt(), aging.toString());
        JsonNode home = call("GET", "/api/info/indicators", admin, null);
        assertEquals(0, home.get("code").asInt());
        assertTrue(home.get("data").get("todo").asInt() >= 0);
    }

    private String token(String account) throws Exception {
        JsonNode body = call("POST", "/api/sys/auth/login", null, Map.of("account", account, "password", "Init@2026", "client", "PC"));
        assertEquals(0, body.get("code").asInt(), body.toString());
        return body.get("data").get("token").asText();
    }

    private JsonNode call(String method, String path, String token, Object body) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        HttpEntity<?> entity = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = http.exchange(path, HttpMethod.valueOf(method), entity, String.class);
        return json.readTree(response.getBody());
    }
}
