#!/usr/bin/env python3
"""把 2026 年业务数据包写成 H2 可执行的 SQL。

导入会替换业务主数据和单据，保留已有登录账号和口令。
数据包没有口令列，新账号初始口令为 Init@2026。
"""

from __future__ import annotations

import argparse
import hashlib
import secrets
from collections import defaultdict
from datetime import date, datetime, timedelta
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

import openpyxl

ROLE_MAP = {
    "系统管理员": "ADMIN",
    "总经理": "MANAGER",
    "采购主管": "PURCHASER",
    "采购员": "PURCHASER",
    "销售总监": "SALES",
    "销售员": "SALES",
    "销售内勤": "SALES",
    "生产主管": "PRODUCER",
    "车间主任": "TEAM_LEAD",
    "班组长": "TEAM_LEAD",
    "操作工": "REPORTER",
    "质量主管": "QC",
    "检验员": "QC",
    "仓储主管": "WH_LEAD",
    "仓管员": "WAREHOUSE",
    "财务主管": "FINANCE",
    "会计": "FINANCE",
    "出纳": "FINANCE",
    "计划员": "PRODUCER",
}
SCOPE_MAP = {
    "ADMIN": "COMPANY",
    "MANAGER": "COMPANY",
    "FINANCE": "COMPANY",
}
SERIAL_PRODUCTS = {"A-204", "C-118", "J-106", "C-124", "R-092", "Z-077"}
QC_TYPE = {
    "来料检验": "IQ",
    "产品检验": "PQ",
    "库存检验": "SK",
    "发货检验": "OQ",
    "退货检验": "RT",
}
QC_RESULT = {"合格": "PASS", "不合格": "REJECT", "让步接收": "CONCESSION"}
LEDGER_TYPE = {
    "期初结存": ("OPEN", "IN"),
    "采购入库": ("WI", "IN"),
    "完工入库": ("PI", "IN"),
    "生产领料": ("MI", "OUT"),
    "销售出库": ("WO", "OUT"),
}


def q(value) -> str:
    if value is None:
        return "NULL"
    text = str(value).replace("'", "''")
    return f"'{text}'"


def n(value, scale=4) -> str:
    if value is None or value == "":
        return "0"
    quant = Decimal("1").scaleb(-scale)
    return str(Decimal(str(value)).quantize(quant, rounding=ROUND_HALF_UP))


def money(value) -> str:
    return n(value, 2)


def as_date(value) -> str:
    if value is None or value == "":
        return "NULL"
    if isinstance(value, datetime):
        return q(value.date().isoformat())
    if isinstance(value, date):
        return q(value.isoformat())
    if isinstance(value, (int, float)) and value > 20000:
        base = datetime(1899, 12, 30) + timedelta(days=float(value))
        return q(base.date().isoformat())
    text = str(value).strip()
    return q(text[:10])


def as_ts(value, fallback="2026-01-01") -> str:
    if value is None or value == "":
        return q(fallback + " 00:00:00")
    if isinstance(value, datetime):
        return q(value.strftime("%Y-%m-%d %H:%M:%S"))
    if isinstance(value, date):
        return q(value.isoformat() + " 00:00:00")
    if isinstance(value, (int, float)) and value > 20000:
        base = datetime(1899, 12, 30) + timedelta(days=float(value))
        return q(base.strftime("%Y-%m-%d %H:%M:%S"))
    text = str(value).strip().replace("T", " ")
    if len(text) == 10:
        text += " 00:00:00"
    return q(text[:19])


def rows(wb, name):
    sheet = wb[name]
    data = list(sheet.iter_rows(values_only=True))
    header = [str(c).strip() if c is not None else "" for c in data[0]]
    out = []
    for raw in data[1:]:
        if raw is None or all(c is None or str(c).strip() == "" for c in raw):
            continue
        out.append({header[i]: raw[i] if i < len(raw) else None for i in range(len(header))})
    return out


def expand_serials(text):
    if not text:
        return []
    text = str(text).strip()
    if "~" not in text:
        return [text]
    start, end = text.split("~", 1)
    prefix = start[:2]
    a = int(start[2:])
    b = int(end[2:])
    width = len(start) - 2
    return [f"{prefix}{i:0{width}d}" for i in range(a, b + 1)]


class Sql:
    def __init__(self):
        self.lines = []
        self.next_id = 8_100_000_000_000

    def add(self, line: str):
        self.lines.append(line)

    def nid(self) -> int:
        self.next_id += 1
        return self.next_id


def password_pair(raw: str):
    salt = secrets.token_hex(16)
    digest = hashlib.sha256(f"{salt}:{raw}".encode()).hexdigest()
    return salt, digest


def build(xlsx: Path) -> str:
    wb = openpyxl.load_workbook(xlsx, data_only=True)
    sql = Sql()
    sql.add("SET REFERENTIAL_INTEGRITY FALSE;")

    clear = [
        "fi_settlement", "fi_payment", "fi_ar_ap", "fi_pay_plan",
        "qc_disposition", "qc_inspection_d", "qc_inspection",
        "pr_work_report_d", "pr_work_report", "pr_order_op", "pr_order",
        "wm_lock", "wm_serial", "wm_batch_flow", "wm_batch_status",
        "wm_ledger", "wm_balance", "wm_bill_d", "wm_bill",
        "pu_arrival", "pu_order_d", "pu_order", "pu_request_d", "pu_request",
        "sd_quote_d", "sd_quote", "sd_order_d", "sd_order",
        "md_bom_item", "md_bom", "md_price", "md_routing", "md_location",
        "md_material", "md_supplier", "md_customer", "md_warehouse",
        "sys_todo", "sys_message", "sys_flow_instance",
    ]
    for table in clear:
        sql.add(f"DELETE FROM {table};")

    depts = rows(wb, "01_部门档案")
    dept_by_name = {}
    for row in depts:
        dept_by_name[row["部门名称"]] = row["部门编码"]
        sql.add(
            "MERGE INTO sys_dept(code, name) KEY(code) VALUES ("
            f"{q(row['部门编码'])}, {q(row['部门名称'])});"
        )

    people = rows(wb, "02_员工账号")
    account_by_name = {}
    for row in people:
        account_by_name[row["姓名"]] = row["工号"]
        role = ROLE_MAP.get(row["系统角色"], "MANAGER")
        scope = SCOPE_MAP.get(role, "DEPT")
        dept = dept_by_name.get(row["所属部门"])
        status = "ENABLED" if row["账号状态"] == "启用" else "DISABLED"
        account = row["工号"]
        if account == "admin":
            sql.add(
                "UPDATE sys_user SET user_name="
                f"{q(row['姓名'])}, dept_code={q(dept)}, data_scope='COMPANY', status='ENABLED' "
                "WHERE account='admin';"
            )
        else:
            salt, digest = password_pair("Init@2026")
            uid = sql.nid()
            sql.add(
                "MERGE INTO sys_user(id, account, password_hash, salt, user_name, dept_code, team_code, "
                "data_scope, status, fail_count, created_at, updated_at) KEY(account) VALUES ("
                f"{uid}, {q(account)}, {q(digest)}, {q(salt)}, {q(row['姓名'])}, {q(dept)}, NULL, "
                f"{q(scope)}, {q(status)}, 0, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');"
            )
        sql.add(
            "DELETE FROM sys_user_role WHERE user_id=(SELECT id FROM sys_user WHERE account="
            f"{q(account)});"
        )
        sql.add(
            "INSERT INTO sys_user_role(user_id, role_code) "
            f"SELECT id, {q(role)} FROM sys_user WHERE account={q(account)};"
        )

    warehouses = rows(wb, "03_仓库档案")
    seen_wh = set()
    for row in warehouses:
        code = row["仓库编码"]
        if code in seen_wh:
            continue
        seen_wh.add(code)
        sql.add(
            "INSERT INTO md_warehouse(id, code, name, wh_type, manager_name, status, created_by, created_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(code)}, {q(row['仓库名称'])}, {q(row['仓库类型'])}, {q(row['负责人'])}, "
            "'ENABLED', 'admin', TIMESTAMP '2026-01-01 00:00:00', 0, FALSE);"
        )
    sql.add(
        "INSERT INTO md_warehouse(id, code, name, wh_type, manager_name, status, created_by, created_at, version, deleted) VALUES ("
        f"{sql.nid()}, '直发', '直发仓', '直发', '王海', 'ENABLED', 'admin', TIMESTAMP '2026-01-01 00:00:00', 0, FALSE);"
    )

    for i, row in enumerate(rows(wb, "07_工序档案"), start=1):
        sql.add(
            "MERGE INTO sys_dict(id, dict_type, code, name, sort_no) KEY(dict_type, code) VALUES ("
            f"{sql.nid()}, 'OP', {q(row['工序编码'])}, {q(row['工序名称'])}, {i});"
        )

    materials = rows(wb, "04_物料档案")
    cost = {}
    units = set()
    for row in materials:
        code = row["物料编码"]
        cost[code] = Decimal(str(row["标准成本"] or 0))
        units.add(row["计量单位"])
        serial = code in SERIAL_PRODUCTS
        stock = row["参与库存"] == "是"
        inspect = stock and row["物料品类"] not in ("服务",)
        wh = row["默认仓库"] or None
        sql.add(
            "INSERT INTO md_material(id, code, name, spec, unit_code, category, batch_flag, serial_flag, inspect_flag, "
            "default_wh, over_receive_rate, status, created_by, created_at, version, deleted, safety_stock, max_stock, ref_price) VALUES ("
            f"{sql.nid()}, {q(code)}, {q(row['物料名称'])}, {q(row['规格型号'])}, {q(row['计量单位'])}, {q(row['物料品类'])}, "
            f"{'TRUE' if stock else 'FALSE'}, {'TRUE' if serial else 'FALSE'}, {'TRUE' if inspect else 'FALSE'}, "
            f"{q(wh) if wh else 'NULL'}, 0.05, 'ENABLED', 'admin', TIMESTAMP '2026-01-01 00:00:00', 0, FALSE, "
            f"{n(row['安全库存'])}, 0, {n(row['采购参考单价'] or row['销售参考单价'] or 0, 6)});"
        )
    for i, unit in enumerate(sorted(u for u in units if u), start=1):
        sql.add(
            "MERGE INTO sys_dict(id, dict_type, code, name, sort_no) KEY(dict_type, code) VALUES ("
            f"{sql.nid()}, 'UNIT', {q(unit)}, {q(unit)}, {i});"
        )

    bom_ids = {}
    for row in rows(wb, "08_BOM清单"):
        parent = row["产品编码"]
        if parent not in bom_ids:
            bom_ids[parent] = sql.nid()
            sql.add(
                "INSERT INTO md_bom(id, parent_code, import_batch, status, created_by, created_at) VALUES ("
                f"{bom_ids[parent]}, {q(parent)}, 'BIZ2026', 'ENABLED', 'admin', TIMESTAMP '2026-01-01 00:00:00');"
            )
        sql.add(
            "INSERT INTO md_bom_item(id, bom_id, child_code, std_qty, loss_rate, effective_date) VALUES ("
            f"{sql.nid()}, {bom_ids[parent]}, {q(row['组件物料编码'])}, {n(row['单件用量'])}, {n(row['损耗率'])}, DATE '2026-01-01');"
        )

    routing = defaultdict(list)
    for row in rows(wb, "09_工艺路线"):
        routing[row["产品编码"]].append(row)
        sql.add(
            "INSERT INTO md_routing(id, product_code, op_no, op_name) VALUES ("
            f"{sql.nid()}, {q(row['产品编码'])}, {q(row['工序编码'])}, {q(row['工序名称'])});"
        )

    for row in rows(wb, "05_客户档案"):
        sql.add(
            "INSERT INTO md_customer(id, code, name, credit_limit, account_days, settle_method, price_policy, contact_name, phone, "
            "status, created_by, created_at, version, deleted, grade, reconcile_info) VALUES ("
            f"{sql.nid()}, {q(row['客户编码'])}, {q(row['客户名称'])}, {money(row['信用额度'])}, {int(row['账期(天)'] or 0)}, "
            f"{q('账期' + str(row['账期(天)']) + '天')}, {q(row['客户等级'])}, {q(row['联系人'])}, {q(row['联系电话'])}, "
            f"'ENABLED', 'admin', TIMESTAMP '2026-01-01 00:00:00', 0, FALSE, {q(row['客户等级'])}, {q(row['所在区域'])});"
        )

    supplier_by_name = {}
    for row in rows(wb, "06_供应商档案"):
        supplier_by_name[row["供应商名称"]] = row["供应商编码"]
        sql.add(
            "INSERT INTO md_supplier(id, code, name, supply_scope, settle_method, account_days, contact_name, phone, "
            "status, created_by, created_at, version, deleted, category, grade, blacklist, qualify_note) VALUES ("
            f"{sql.nid()}, {q(row['供应商编码'])}, {q(row['供应商名称'])}, {q(row['主营类别'])}, {q(row['结算方式'])}, "
            f"{int(row['账期(天)'] or 0)}, {q(row['联系人'])}, {q(row['联系电话'])}, 'ENABLED', 'admin', "
            f"TIMESTAMP '2026-01-01 00:00:00', 0, FALSE, {q(row['主营类别'])}, {q(row['供应商评级'])}, FALSE, {q(row['资质认证'])});"
        )

    for row in rows(wb, "10_采购申请单"):
        buyer = account_by_name.get(row["申请人"], "admin")
        dept = dept_by_name.get(row["申请部门"], "D02")
        sql.add(
            "INSERT INTO pu_request(id, bill_no, dept_code, need_date, status, remark, po_no, created_by, created_at) VALUES ("
            f"{sql.nid()}, {q(row['申请单号'])}, {q(dept)}, {as_date(row['申请日期'])}, 'CLOSED', {q(row['用途'])}, "
            f"{q(row['转采购订单号'])}, {q(buyer)}, {as_ts(row['申请日期'])});"
        )
        sql.add(
            "INSERT INTO pu_request_d(id, bill_no, line_no, material_code, qty) VALUES ("
            f"{sql.nid()}, {q(row['申请单号'])}, 1, {q(row['物料编码'])}, {n(row['需求数量'])});"
        )

    po_lines = rows(wb, "11_采购订单明细")
    po_seen = set()
    arrived = defaultdict(lambda: Decimal("0"))
    inbound_rows = rows(wb, "12_采购入库单")
    for row in inbound_rows:
        arrived[(row["采购单号"], row["物料编码"])] += Decimal(str(row["入库数量"] or 0))
    for row in po_lines:
        bill = row["采购单号"]
        status = "DRAFT" if row["订单状态"] == "草稿" else "CLOSED"
        buyer = account_by_name.get(row["采购员"], "admin")
        if bill not in po_seen:
            po_seen.add(bill)
            sql.add(
                "INSERT INTO pu_order(id, bill_no, supplier_code, order_date, delivery_date, status, amount, tax_rate, remark, "
                "dept_code, created_by, created_at, version, deleted) VALUES ("
                f"{sql.nid()}, {q(bill)}, {q(row['供应商编码'])}, {as_date(row['下单日期'])}, {as_date(row['交期'])}, "
                f"{q(status)}, {money(row['含税金额'])}, {n(row['税率'])}, {q(row['采购类型'])}, 'D02', {q(buyer)}, "
                f"{as_ts(row['下单日期'])}, 0, FALSE);"
            )
        qty = Decimal(str(row["数量"] or 0))
        tax_price = Decimal(str(row["含税单价"] or 0))
        untaxed = (Decimal(str(row["不含税金额"] or 0)) / qty) if qty else Decimal("0")
        got = arrived.get((bill, row["物料编码"]), Decimal("0"))
        sql.add(
            "INSERT INTO pu_order_d(id, bill_no, line_no, material_code, qty, price, tax_price, tax_amount, arrived_qty) VALUES ("
            f"{sql.nid()}, {q(bill)}, {int(row['行号'])}, {q(row['物料编码'])}, {n(qty)}, {n(untaxed, 6)}, "
            f"{n(tax_price, 6)}, {money(row['含税金额'])}, {n(got)});"
        )

    customer_by_name = {row["客户名称"]: row["客户编码"] for row in rows(wb, "05_客户档案")}
    for row in inbound_rows:
        bill = row["入库单号"]
        supplier = supplier_by_name.get(row["供应商名称"])
        keeper = account_by_name.get(row["收货人"], "admin")
        qty = Decimal(str(row["入库数量"] or 0))
        price = (Decimal(str(row["不含税金额"] or 0)) / qty) if qty else Decimal("0")
        sql.add(
            "INSERT INTO wm_bill(id, bill_no, bill_type, warehouse_code, partner_code, partner_type, source_bill, source_type, "
            "status, amount, posting_no, remark, dept_code, created_by, created_at, audit_by, audit_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(bill)}, 'WI', {q(row['仓库'])}, {q(supplier)}, 'SUPPLIER', {q(row['采购单号'])}, 'PO', "
            f"'AUDITED', {money(row['含税金额'])}, 1, {q(row['业务类型'])}, 'D06', {q(keeper)}, {as_ts(row['入库日期'])}, "
            f"{q(keeper)}, {as_ts(row['入库日期'])}, 0, FALSE);"
        )
        sql.add(
            "INSERT INTO wm_bill_d(id, bill_no, line_no, material_code, batch_no, serial_no, qty, price, amount, warehouse_code, manual_flag) VALUES ("
            f"{sql.nid()}, {q(bill)}, 1, {q(row['物料编码'])}, {q(row['批次号'] or '-')}, NULL, {n(qty)}, {n(price, 6)}, "
            f"{money(row['不含税金额'])}, {q(row['仓库'])}, FALSE);"
        )
        sql.add(
            "INSERT INTO pu_arrival(id, arrival_no, po_no, line_no, material_code, qty, batch_no, need_inspect, inbound_bill_no, status, created_by, created_at) VALUES ("
            f"{sql.nid()}, {q('DH-' + bill)}, {q(row['采购单号'])}, 1, {q(row['物料编码'])}, {n(qty)}, {q(row['批次号'])}, "
            f"TRUE, {q(bill)}, 'INBOUND', {q(keeper)}, {as_ts(row['入库日期'])});"
        )

    so_lines = rows(wb, "13_销售订单明细")
    so_status = {"待确认": "SUBMITTED", "已排产": "AUDITED", "发货中": "AUDITED", "已签收": "CLOSED"}
    shipped = defaultdict(lambda: Decimal("0"))
    outbound_rows = rows(wb, "14_销售出库单")
    for row in outbound_rows:
        shipped[(row["关联订单号"], row["产品编码"])] += Decimal(str(row["数量"] or 0))
    so_seen = {}
    for row in so_lines:
        bill = row["销售单号"]
        amount = Decimal(str(row["含税金额"] or 0))
        if bill not in so_seen:
            so_seen[bill] = {
                "customer": row["客户编码"],
                "date": row["订单日期"],
                "delivery": row["交期"],
                "status": so_status.get(row["订单状态"], "AUDITED"),
                "amount": amount,
                "tax": row["税率"],
                "remark": row["返利政策"],
                "user": account_by_name.get(row["业务员"], "admin"),
            }
        else:
            so_seen[bill]["amount"] += amount
        qty = Decimal(str(row["数量"] or 0))
        tax_price = Decimal(str(row["含税单价"] or 0))
        untaxed = (Decimal(str(row["不含税金额"] or 0)) / qty) if qty else Decimal("0")
        sql.add(
            "INSERT INTO sd_order_d(id, bill_no, line_no, material_code, qty, price, tax_price, tax_amount, shipped_qty, returned_qty) VALUES ("
            f"{sql.nid()}, {q(bill)}, {int(row['行号'])}, {q(row['产品编码'])}, {n(qty)}, {n(untaxed, 6)}, {n(tax_price, 6)}, "
            f"{money(row['含税金额'])}, {n(shipped.get((bill, row['产品编码']), 0))}, 0);"
        )
    for bill, head in so_seen.items():
        sql.add(
            "INSERT INTO sd_order(id, bill_no, customer_code, order_date, delivery_date, price_policy, status, amount, tax_rate, remark, "
            "dept_code, created_by, created_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(bill)}, {q(head['customer'])}, {as_date(head['date'])}, {as_date(head['delivery'])}, "
            f"{q(head['remark'])}, {q(head['status'])}, {money(head['amount'])}, {n(head['tax'])}, {q(head['remark'])}, "
            f"'D03', {q(head['user'])}, {as_ts(head['date'])}, 0, FALSE);"
        )

    orders = rows(wb, "15_生产工单")
    mo_status = {"完工": "CLOSED", "在制": "AUDITED"}
    for row in orders:
        planner = account_by_name.get(row["计划员"], "admin")
        sql.add(
            "INSERT INTO pr_order(id, bill_no, product_code, qty, start_date, end_date, source_type, source_bill, status, "
            "finished_qty, inbound_qty, over_report_rate, remark, dept_code, created_by, created_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(row['生产工单号'])}, {q(row['产品编码'])}, {n(row['计划数量'])}, {as_date(row['开工日期'])}, "
            f"{as_date(row['计划完工日期'])}, 'MANUAL', NULL, {q(mo_status.get(row['工单状态'], 'AUDITED'))}, "
            f"{n(row['已入库数量'])}, {n(row['已入库数量'])}, 0.05, {q(row['车间/产线'])}, 'D04', {q(planner)}, "
            f"{as_ts(row['开工日期'])}, 0, FALSE);"
        )
        for step in routing.get(row["产品编码"], []):
            sql.add(
                "INSERT INTO pr_order_op(id, bill_no, op_no, op_name, plan_qty, good_qty, bad_qty) VALUES ("
                f"{sql.nid()}, {q(row['生产工单号'])}, {q(step['工序编码'])}, {q(step['工序名称'])}, {n(row['计划数量'])}, 0, 0);"
            )

    issue_groups = defaultdict(list)
    for row in rows(wb, "16_生产领料单"):
        issue_groups[row["领料单号"]].append(row)
    for bill, lines in issue_groups.items():
        head = lines[0]
        keeper = account_by_name.get(head["领料人"], "admin")
        amount = sum((cost.get(line["物料编码"], Decimal("0")) * Decimal(str(line["实发数量"] or 0)) for line in lines), Decimal("0"))
        sql.add(
            "INSERT INTO wm_bill(id, bill_no, bill_type, warehouse_code, partner_code, partner_type, source_bill, source_type, "
            "status, amount, posting_no, remark, dept_code, created_by, created_at, audit_by, audit_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(bill)}, 'MI', {q(head['领料仓库'])}, NULL, NULL, {q(head['生产工单号'])}, 'MO', "
            f"'AUDITED', {money(amount)}, 1, {q(head['备注'])}, 'D06', {q(keeper)}, {as_ts(head['领料日期'])}, "
            f"{q(keeper)}, {as_ts(head['领料日期'])}, 0, FALSE);"
        )
        for i, line in enumerate(lines, start=1):
            qty = Decimal(str(line["实发数量"] or 0))
            price = cost.get(line["物料编码"], Decimal("0"))
            sql.add(
                "INSERT INTO wm_bill_d(id, bill_no, line_no, material_code, batch_no, serial_no, qty, price, amount, warehouse_code, manual_flag) VALUES ("
                f"{sql.nid()}, {q(bill)}, {i}, {q(line['物料编码'])}, {q(line['批次号'] or '-')}, NULL, {n(qty)}, {n(price, 6)}, "
                f"{money(price * qty)}, {q(line['领料仓库'])}, FALSE);"
            )

    report_good = defaultdict(lambda: Decimal("0"))
    report_bad = defaultdict(lambda: Decimal("0"))
    report_status = {"已确认": "AUDITED", "已审核": "AUDITED", "已提交": "SUBMITTED"}
    for row in rows(wb, "20_报工记录"):
        worker = account_by_name.get(row["报工人"], "admin")
        mode = "MANUAL" if row["报工方式"] == "手动录入" else "SCAN"
        status = report_status.get(row["审核状态"], "SUBMITTED")
        stamp = row["报工时间"] or row["报工日期"]
        sql.add(
            "INSERT INTO pr_work_report(id, report_no, order_no, op_no, good_qty, bad_qty, work_hours, worker_code, team_code, "
            "report_mode, source_type, status, created_by, created_at, remark, audit_status) VALUES ("
            f"{sql.nid()}, {q(row['报工单号'])}, {q(row['生产工单号'])}, {q(row['工序编码'])}, {n(row['合格数'])}, {n(row['不良数'])}, "
            f"{n(row['工时(小时)'], 2)}, {q(worker)}, NULL, {q(mode)}, 'SITE', {q(status)}, {q(worker)}, {as_ts(stamp)}, "
            f"{q(row['车间/产线'])}, {q(status)});"
        )
        if status == "AUDITED":
            key = (row["生产工单号"], row["工序编码"])
            report_good[key] += Decimal(str(row["合格数"] or 0))
            report_bad[key] += Decimal(str(row["不良数"] or 0))
    for (order_no, op_no), good in report_good.items():
        sql.add(
            "UPDATE pr_order_op SET good_qty="
            f"{n(good)}, bad_qty={n(report_bad[(order_no, op_no)])} WHERE bill_no={q(order_no)} AND op_no={q(op_no)};"
        )

    serial_state = {}
    for row in rows(wb, "17_完工入库单"):
        bill = row["入库单号"]
        keeper = account_by_name.get(row["仓管员"], "admin")
        qty = Decimal(str(row["入库数量"] or 0))
        price = cost.get(row["产品编码"], Decimal("0"))
        serial_text = row["序列号段"]
        sql.add(
            "INSERT INTO wm_bill(id, bill_no, bill_type, warehouse_code, source_bill, source_type, status, amount, posting_no, "
            "remark, dept_code, created_by, created_at, audit_by, audit_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(bill)}, 'PI', {q(row['仓库'])}, {q(row['生产工单号'])}, 'MO', 'AUDITED', {money(price * qty)}, 1, "
            f"{q(row['检验单号'])}, 'D06', {q(keeper)}, {as_ts(row['入库日期'])}, {q(keeper)}, {as_ts(row['入库日期'])}, 0, FALSE);"
        )
        sql.add(
            "INSERT INTO wm_bill_d(id, bill_no, line_no, material_code, batch_no, serial_no, qty, price, amount, warehouse_code, manual_flag) VALUES ("
            f"{sql.nid()}, {q(bill)}, 1, {q(row['产品编码'])}, {q(row['批次号'] or '-')}, {q(serial_text) if serial_text else 'NULL'}, "
            f"{n(qty)}, {n(price, 6)}, {money(price * qty)}, {q(row['仓库'])}, FALSE);"
        )
        for serial in expand_serials(serial_text):
            serial_state[serial] = (row["产品编码"], row["批次号"], "IN_STOCK")

    out_groups = defaultdict(list)
    for row in outbound_rows:
        out_groups[row["出库单号"]].append(row)
    for bill, lines in out_groups.items():
        head = lines[0]
        customer = customer_by_name.get(head["客户名称"])
        seller = account_by_name.get(head["业务员"], "admin")
        amount = sum((Decimal(str(line["含税金额"] or 0)) for line in lines), Decimal("0"))
        sql.add(
            "INSERT INTO wm_bill(id, bill_no, bill_type, warehouse_code, partner_code, partner_type, source_bill, source_type, "
            "status, amount, posting_no, remark, dept_code, created_by, created_at, audit_by, audit_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(bill)}, 'WO', {q(head['出库仓库'])}, {q(customer)}, 'CUSTOMER', {q(head['关联订单号'])}, 'SO', "
            f"'AUDITED', {money(amount)}, 1, {q(head['业务类型'])}, 'D06', {q(seller)}, {as_ts(head['出库日期'])}, "
            f"{q(seller)}, {as_ts(head['出库日期'])}, 0, FALSE);"
        )
        for line in lines:
            qty = Decimal(str(line["数量"] or 0))
            untaxed = Decimal(str(line["不含税金额"] or 0))
            price = (untaxed / qty) if qty else Decimal("0")
            sql.add(
                "INSERT INTO wm_bill_d(id, bill_no, line_no, material_code, batch_no, serial_no, qty, price, amount, warehouse_code, manual_flag) VALUES ("
                f"{sql.nid()}, {q(bill)}, {int(line['行号'])}, {q(line['产品编码'])}, {q(line['批次号'] or '-')}, "
                f"{q(line['序列号']) if line['序列号'] else 'NULL'}, {n(qty)}, {n(price, 6)}, {money(untaxed)}, "
                f"{q(line['出库仓库'])}, FALSE);"
            )
            for serial in expand_serials(line["序列号"]):
                prev = serial_state.get(serial)
                material = line["产品编码"]
                batch = line["批次号"]
                if prev:
                    material, batch, _ = prev
                serial_state[serial] = (material, batch, "SHIPPED")

    for serial, (material, batch, status) in serial_state.items():
        sql.add(
            "INSERT INTO wm_serial(serial_no, material_code, batch_no, location, status, updated_at) VALUES ("
            f"{q(serial)}, {q(material)}, {q(batch)}, NULL, {q(status)}, TIMESTAMP '2026-12-20 00:00:00');"
        )

    for row in rows(wb, "18_质量检验单"):
        inspector = account_by_name.get(row["检验员"], "admin")
        conclusion = QC_RESULT.get(row["检验结果"], "PASS")
        sql.add(
            "INSERT INTO qc_inspection(id, bill_no, inspect_type, source_bill, material_code, batch_no, qty, conclusion, reason, "
            "authorized, status, dept_code, created_by, created_at, judged_by, judged_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(row['检验单号'])}, {q(QC_TYPE.get(row['检验类型'], 'IQ'))}, {q(row['关联单据'])}, {q(row['物料编码'])}, "
            f"{q(row['批次号'])}, {n(row['送检数量'])}, {q(conclusion)}, {q(row['不良项目'])}, "
            f"{'TRUE' if conclusion == 'CONCESSION' else 'FALSE'}, 'AUDITED', 'D05', {q(inspector)}, {as_ts(row['检验日期'])}, "
            f"{q(inspector)}, {as_ts(row['检验日期'])}, 0, FALSE);"
        )
        sql.add(
            "INSERT INTO qc_inspection_d(id, bill_no, line_no, item_name, sample_rule, judge_std, measured_value, result_flag) VALUES ("
            f"{sql.nid()}, {q(row['检验单号'])}, 1, {q(row['检验类型'])}, {q('抽样' + str(row['抽样数量']))}, "
            f"{q(row['处置方式'] or row['检验结果'])}, {q(str(row['合格数']) + '/' + str(row['抽样数量']))}, {q(conclusion)});"
        )
        if row["批次号"]:
            batch_status = "AVAILABLE" if conclusion in ("PASS", "CONCESSION") else "HOLD"
            sql.add(
                "MERGE INTO wm_batch_status(material_code, batch_no, status, inspection_no) KEY(material_code, batch_no) VALUES ("
                f"{q(row['物料编码'])}, {q(row['批次号'])}, {q(batch_status)}, {q(row['检验单号'])});"
            )

    for row in rows(wb, "19_不合格处置单"):
        owner = account_by_name.get(row["责任人"], "admin")
        reason = f"{row['处置单号']} {row['不合格原因']} 损失{row['质量损失金额']}"
        sql.add(
            "INSERT INTO qc_disposition(id, inspection_no, action_name, reason, created_by, created_at) VALUES ("
            f"{sql.nid()}, {q(row['关联检验单'])}, {q(row['处置方式'])}, {q(reason[:200])}, {q(owner)}, {as_ts(row['发生日期'])});"
        )

    batch_qty = defaultdict(lambda: Decimal("0"))
    line_no = defaultdict(int)
    for row in rows(wb, "22_出入库流水"):
        bill_type, direction = LEDGER_TYPE.get(row["业务类型"], ("OPEN", "IN"))
        qty = Decimal(str(row["入库数量"] or 0)) if direction == "IN" else Decimal(str(row["出库数量"] or 0))
        batch = row["批次号"] or "-"
        key = (row["物料编码"], row["仓库"], batch)
        if direction == "IN":
            batch_qty[key] += qty
        else:
            batch_qty[key] -= qty
        price = cost.get(row["物料编码"], Decimal("0"))
        source = str(row["单据号"])
        line_no[source] += 1
        sql.add(
            "INSERT INTO wm_ledger(id, material_code, warehouse_code, batch_no, bill_type, direction, qty, price, amount, "
            "balance_qty, balance_amount, source_bill, source_line, posting_no, partner_code, occurred_at) VALUES ("
            f"{sql.nid()}, {q(row['物料编码'])}, {q(row['仓库'])}, {q(batch)}, {q(bill_type)}, {q(direction)}, {n(qty)}, "
            f"{n(price, 6)}, {money(price * qty)}, {n(row['结存数量'])}, {money(price * Decimal(str(row['结存数量'] or 0)))}, "
            f"{q(source)}, {line_no[source]}, 1, NULL, {as_ts(row['日期'])});"
        )
        sql.add(
            "INSERT INTO wm_batch_flow(id, batch_no, serial_no, direction, source_bill, source_type, dest_bill, qty, partner_code, "
            "occurred_at, breakpoint_flag, remark) VALUES ("
            f"{sql.nid()}, {q(batch)}, NULL, {q(direction)}, {q(source)}, {q(bill_type)}, {q(row['关联单据'])}, {n(qty)}, NULL, "
            f"{as_ts(row['日期'])}, FALSE, {q(row['业务类型'])});"
        )

    snap = {(row["物料编码"], row["仓库"]): row for row in rows(wb, "21_库存台账")}
    for (material, warehouse, batch), qty in batch_qty.items():
        if qty == 0:
            continue
        unit = Decimal(str(snap.get((material, warehouse), {}).get("单位成本") or cost.get(material, 0)))
        sql.add(
            "INSERT INTO wm_balance(id, material_code, warehouse_code, batch_no, on_hand, locked_qty, amount, version, updated_at) VALUES ("
            f"{sql.nid()}, {q(material)}, {q(warehouse)}, {q(batch)}, {n(qty)}, 0, {money(unit * qty)}, 0, TIMESTAMP '2026-12-20 00:00:00');"
        )

    ar_ids = {}
    for row in rows(wb, "23_应收单"):
        amount = Decimal(str(row["含税金额"] or 0))
        settled = Decimal(str(row["已收金额"] or 0))
        status = "CLOSED" if row["状态"] == "已结清" else "OPEN"
        rid = sql.nid()
        ar_ids[row["应收单号"]] = rid
        sql.add(
            "INSERT INTO fi_ar_ap(id, direction, partner_code, source_bill, bill_date, amount, settled_amount, due_date, status, created_at) VALUES ("
            f"{rid}, 'AR', {q(row['客户编码'])}, {q(row['关联出库单'])}, {as_date(row['业务日期'])}, {money(amount)}, "
            f"{money(settled)}, {as_date(row['到期日'])}, {q(status)}, {as_ts(row['业务日期'])});"
        )

    ap_ids = {}
    for row in rows(wb, "25_应付单"):
        amount = Decimal(str(row["含税金额"] or 0))
        settled = Decimal(str(row["已付金额"] or 0))
        status = "CLOSED" if row["状态"] == "已结清" else "OPEN"
        rid = sql.nid()
        ap_ids[row["应付单号"]] = rid
        sql.add(
            "INSERT INTO fi_ar_ap(id, direction, partner_code, source_bill, bill_date, amount, settled_amount, due_date, status, created_at) VALUES ("
            f"{rid}, 'AP', {q(row['供应商编码'])}, {q(row['关联入库单'])}, {as_date(row['业务日期'])}, {money(amount)}, "
            f"{money(settled)}, {as_date(row['到期日'])}, {q(status)}, {as_ts(row['业务日期'])});"
        )

    settle_line = 1
    for row in rows(wb, "24_收款记录"):
        handler = account_by_name.get(row["经办人"], "admin")
        sql.add(
            "INSERT INTO fi_payment(id, bill_no, direction, partner_code, amount, used_amount, settle_method, pay_date, status, "
            "dept_code, remark, created_by, created_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(row['收款单号'])}, 'IN', {q(row['客户编码'])}, {money(row['收款金额'])}, {money(row['收款金额'])}, "
            f"{q(row['收款方式'])}, {as_date(row['收款日期'])}, 'AUDITED', 'D07', {q(row['备注'])}, {q(handler)}, "
            f"{as_ts(row['收款日期'])}, 0, FALSE);"
        )
        ar_id = ar_ids.get(row["关联应收单"])
        if ar_id:
            sql.add(
                "INSERT INTO fi_settlement(id, settle_no, line_no, direction, ar_ap_id, payment_no, amount, settle_date, status, operator_account, created_at) VALUES ("
                f"{sql.nid()}, {q('HX-' + row['收款单号'])}, 1, 'AR', {ar_id}, {q(row['收款单号'])}, {money(row['收款金额'])}, "
                f"{as_date(row['收款日期'])}, 'SETTLED', {q(handler)}, {as_ts(row['收款日期'])});"
            )
            settle_line += 1

    for row in rows(wb, "26_付款记录"):
        handler = account_by_name.get(row["经办人"], "admin")
        sql.add(
            "INSERT INTO fi_payment(id, bill_no, direction, partner_code, amount, used_amount, settle_method, pay_date, status, "
            "dept_code, remark, created_by, created_at, version, deleted) VALUES ("
            f"{sql.nid()}, {q(row['付款单号'])}, 'OUT', {q(row['供应商编码'])}, {money(row['付款金额'])}, {money(row['付款金额'])}, "
            f"{q(row['付款方式'])}, {as_date(row['付款日期'])}, 'AUDITED', 'D07', {q(row['备注'])}, {q(handler)}, "
            f"{as_ts(row['付款日期'])}, 0, FALSE);"
        )
        ap_id = ap_ids.get(row["关联应付单"])
        if ap_id:
            sql.add(
                "INSERT INTO fi_settlement(id, settle_no, line_no, direction, ar_ap_id, payment_no, amount, settle_date, status, operator_account, created_at) VALUES ("
                f"{sql.nid()}, {q('HX-' + row['付款单号'])}, 1, 'AP', {ap_id}, {q(row['付款单号'])}, {money(row['付款金额'])}, "
                f"{as_date(row['付款日期'])}, 'SETTLED', {q(handler)}, {as_ts(row['付款日期'])});"
            )

    for row in rows(wb, "27_消息待办"):
        title = str(row["标题"] or "")[:256]
        content = f"{row['类别']} {row['来源']} {row['优先级']} {row['关联单据'] or ''}".strip()
        read = "TRUE" if row["状态"] in ("已读", "已办") else "FALSE"
        sql.add(
            "INSERT INTO sys_message(id, user_account, title, content, read_flag, created_at) VALUES ("
            f"{sql.nid()}, 'admin', {q(title)}, {q(content[:1000])}, {read}, {as_ts(row['时间'])});"
        )
        if row["状态"] == "待办":
            sql.add(
                "INSERT INTO sys_todo(id, user_account, bill_type, bill_no, title, status, created_at) VALUES ("
                f"{sql.nid()}, 'admin', 'MSG', {q(row['关联单据'] or row['消息编号'])}, {q(title)}, 'OPEN', {as_ts(row['时间'])});"
            )

    sql.add("SET REFERENTIAL_INTEGRITY TRUE;")
    return "\n".join(sql.lines) + "\n"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("xlsx")
    parser.add_argument("sql")
    args = parser.parse_args()
    Path(args.sql).write_text(build(Path(args.xlsx)), encoding="utf-8")
    print(args.sql)


if __name__ == "__main__":
    main()
