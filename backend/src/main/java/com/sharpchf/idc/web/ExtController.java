package com.sharpchf.idc.web;

import com.sharpchf.idc.common.ApiResult;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.svc.ExtSvc;
import com.sharpchf.idc.svc.SystemSvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class ExtController {
    private final ExtSvc ext;
    private final SystemSvc system;

    public ExtController(ExtSvc ext, SystemSvc system) {
        this.ext = ext;
        this.system = system;
    }

    @GetMapping("/api/sys/auth/captcha")
    public ApiResult captcha() {
        return ApiResult.ok(system.captcha());
    }

    @PostMapping("/api/sys/auth/forgot")
    public ApiResult forgot(@RequestBody Map<String, Object> body) {
        body.put("requireCaptcha", true);
        return ApiResult.ok(ext.forgot(body));
    }

    @PostMapping("/api/sys/auth/reset")
    public ApiResult reset(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.reset(body));
    }

    @GetMapping("/api/info/dashboard")
    public ApiResult dashboard() {
        return ApiResult.ok(ext.dashboard());
    }

    @PostMapping("/api/pu/request")
    public ApiResult createRequest(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.createRequest(body));
    }

    @GetMapping("/api/pu/request")
    public ApiResult requests() {
        return ApiResult.ok(ext.requests());
    }

    @PostMapping("/api/pu/request/{billNo}/action")
    public ApiResult requestAction(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.requestAction(billNo, Vals.req(body, "action", "动作")));
    }

    @PostMapping("/api/pu/request/{billNo}/order")
    public ApiResult requestToPo(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.requestToPo(billNo, body));
    }

    @PostMapping("/api/sd/quote")
    public ApiResult createQuote(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.createQuote(body));
    }

    @GetMapping("/api/sd/quote")
    public ApiResult quotes() {
        return ApiResult.ok(ext.quotes());
    }

    @PostMapping("/api/sd/quote/{billNo}/action")
    public ApiResult quoteAction(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.quoteAction(billNo, Vals.req(body, "action", "动作")));
    }

    @PostMapping("/api/sd/quote/{billNo}/order")
    public ApiResult quoteToSo(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.quoteToSo(billNo, body));
    }

    @GetMapping("/api/report/biz/{kind}")
    public ApiResult report(@PathVariable String kind) {
        return ApiResult.ok(ext.report(kind));
    }

    @PostMapping("/api/pr/work-report/{reportNo}/audit")
    public ApiResult auditReport(@PathVariable String reportNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.auditReport(reportNo, Vals.req(body, "action", "动作"), Vals.str(body, "reason")));
    }

    @PostMapping("/api/qc/inspection/{billNo}/dispose")
    public ApiResult dispose(@PathVariable String billNo, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.dispose(billNo, body));
    }

    @GetMapping("/api/qc/inspection/{billNo}/dispose")
    public ApiResult dispositions(@PathVariable String billNo) {
        return ApiResult.ok(ext.dispositions(billNo));
    }

    @PostMapping("/api/fi/pay-plan")
    public ApiResult savePlan(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.savePlan(body));
    }

    @GetMapping("/api/fi/pay-plan")
    public ApiResult plans() {
        return ApiResult.ok(ext.plans());
    }

    @GetMapping("/api/wm/location")
    public ApiResult locations() {
        return ApiResult.ok(ext.locations());
    }

    @PostMapping("/api/wm/location")
    public ApiResult saveLocation(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.saveLocation(body));
    }

    @GetMapping("/api/md/routing")
    public ApiResult routing(@RequestParam String productCode) {
        return ApiResult.ok(ext.routing(productCode));
    }

    @PostMapping("/api/md/routing")
    public ApiResult saveRouting(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.saveRouting(body));
    }

    @GetMapping("/api/sys/dicts")
    public ApiResult dicts(@RequestParam(required = false) String dictType) {
        return ApiResult.ok(ext.dicts(dictType));
    }

    @PostMapping("/api/sys/dicts")
    public ApiResult saveDict(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.saveDict(body));
    }

    @GetMapping("/api/sys/depts")
    public ApiResult depts() {
        return ApiResult.ok(ext.depts());
    }

    @PostMapping("/api/sys/depts")
    public ApiResult saveDept(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.saveDept(body));
    }

    @GetMapping("/api/sys/login-logs")
    public ApiResult loginLogs() {
        return ApiResult.ok(ext.loginLogs());
    }

    @GetMapping("/api/sys/flows")
    public ApiResult flows() {
        return ApiResult.ok(ext.flows());
    }

    @PutMapping("/api/sys/flows")
    public ApiResult saveFlow(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(ext.saveFlow(body));
    }

    @PostMapping("/api/sys/backup")
    public ApiResult backup() throws Exception {
        return ApiResult.ok(ext.backup());
    }

    @GetMapping("/api/wm/warnings")
    public ApiResult warnings() {
        return ApiResult.ok(Map.of("lowStock", ext.lowStock(), "overStock", ext.overStock(), "staleStock", ext.staleStock()));
    }
}
