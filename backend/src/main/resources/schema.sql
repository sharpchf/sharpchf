-- 综合指标数据中心系统核心表。台账只由已审核单据写入。

CREATE TABLE IF NOT EXISTS sys_dept (
  code VARCHAR(32) PRIMARY KEY,
  name VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT PRIMARY KEY,
  account VARCHAR(32) NOT NULL UNIQUE,
  password_hash VARCHAR(128) NOT NULL,
  salt VARCHAR(64) NOT NULL,
  user_name VARCHAR(64) NOT NULL,
  dept_code VARCHAR(32),
  team_code VARCHAR(32),
  data_scope VARCHAR(16) NOT NULL,
  status VARCHAR(16) NOT NULL,
  fail_count INT NOT NULL DEFAULT 0,
  locked_until TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_role (
  code VARCHAR(32) PRIMARY KEY,
  name VARCHAR(64) NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_user_role (
  user_id BIGINT NOT NULL,
  role_code VARCHAR(32) NOT NULL,
  PRIMARY KEY (user_id, role_code)
);

CREATE TABLE IF NOT EXISTS sys_menu (
  code VARCHAR(64) PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  path VARCHAR(128) NOT NULL,
  sort_no INT NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_role_menu (
  role_code VARCHAR(32) NOT NULL,
  menu_code VARCHAR(64) NOT NULL,
  PRIMARY KEY (role_code, menu_code)
);

CREATE TABLE IF NOT EXISTS sys_dict (
  id BIGINT PRIMARY KEY,
  dict_type VARCHAR(64) NOT NULL,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  sort_no INT NOT NULL,
  UNIQUE (dict_type, code)
);

CREATE TABLE IF NOT EXISTS sys_param (
  param_key VARCHAR(64) PRIMARY KEY,
  param_value VARCHAR(256) NOT NULL,
  remark VARCHAR(256)
);

CREATE TABLE IF NOT EXISTS sys_log (
  id BIGINT PRIMARY KEY,
  user_account VARCHAR(32),
  module_name VARCHAR(64),
  action_name VARCHAR(64),
  object_key VARCHAR(128),
  before_text CLOB,
  after_text CLOB,
  ip VARCHAR(64),
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_login_log (
  id BIGINT PRIMARY KEY,
  account VARCHAR(32),
  success BOOLEAN NOT NULL,
  ip VARCHAR(64),
  message VARCHAR(256),
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_seq (
  seq_key VARCHAR(80) PRIMARY KEY,
  seq_value INT NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_flow_def (
  id BIGINT PRIMARY KEY,
  bill_type VARCHAR(16) NOT NULL,
  node_no INT NOT NULL,
  node_name VARCHAR(64) NOT NULL,
  role_code VARCHAR(32) NOT NULL,
  UNIQUE (bill_type, node_no)
);

CREATE TABLE IF NOT EXISTS sys_flow_instance (
  id BIGINT PRIMARY KEY,
  bill_type VARCHAR(16) NOT NULL,
  bill_no VARCHAR(64) NOT NULL,
  node_no INT NOT NULL,
  node_name VARCHAR(64) NOT NULL,
  role_code VARCHAR(32),
  handler_account VARCHAR(32),
  action_name VARCHAR(32),
  comment_text VARCHAR(500),
  status VARCHAR(16) NOT NULL,
  acted_at TIMESTAMP,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_todo (
  id BIGINT PRIMARY KEY,
  user_account VARCHAR(32) NOT NULL,
  bill_type VARCHAR(16) NOT NULL,
  bill_no VARCHAR(64) NOT NULL,
  title VARCHAR(256) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  done_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS sys_message (
  id BIGINT PRIMARY KEY,
  user_account VARCHAR(32) NOT NULL,
  title VARCHAR(256) NOT NULL,
  content VARCHAR(1000) NOT NULL,
  read_flag BOOLEAN NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_pref (
  user_account VARCHAR(32) PRIMARY KEY,
  columns_json CLOB,
  page_size INT NOT NULL,
  subscribe VARCHAR(256),
  remind_mode VARCHAR(32)
);

CREATE TABLE IF NOT EXISTS sys_idem (
  idem_key VARCHAR(160) PRIMARY KEY,
  response_body CLOB NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_task (
  task_id VARCHAR(40) PRIMARY KEY,
  task_type VARCHAR(32) NOT NULL,
  status VARCHAR(16) NOT NULL,
  file_path VARCHAR(512),
  row_count INT,
  error_msg VARCHAR(500),
  created_by VARCHAR(32),
  created_at TIMESTAMP NOT NULL,
  finished_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS md_material (
  id BIGINT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  spec VARCHAR(128),
  unit_code VARCHAR(32) NOT NULL,
  category VARCHAR(32) NOT NULL,
  batch_flag BOOLEAN NOT NULL,
  serial_flag BOOLEAN NOT NULL,
  inspect_flag BOOLEAN NOT NULL,
  default_wh VARCHAR(32),
  over_receive_rate DECIMAL(10,4) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_by VARCHAR(32),
  created_at TIMESTAMP,
  updated_by VARCHAR(32),
  updated_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS md_supplier (
  id BIGINT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  supply_scope VARCHAR(256),
  settle_method VARCHAR(32),
  account_days INT NOT NULL,
  contact_name VARCHAR(64),
  phone VARCHAR(32),
  status VARCHAR(16) NOT NULL,
  created_by VARCHAR(32),
  created_at TIMESTAMP,
  updated_by VARCHAR(32),
  updated_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS md_customer (
  id BIGINT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  credit_limit DECIMAL(18,2) NOT NULL,
  account_days INT NOT NULL,
  settle_method VARCHAR(32),
  price_policy VARCHAR(32),
  contact_name VARCHAR(64),
  phone VARCHAR(32),
  status VARCHAR(16) NOT NULL,
  created_by VARCHAR(32),
  created_at TIMESTAMP,
  updated_by VARCHAR(32),
  updated_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS md_warehouse (
  id BIGINT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  wh_type VARCHAR(32),
  manager_name VARCHAR(64),
  status VARCHAR(16) NOT NULL,
  created_by VARCHAR(32),
  created_at TIMESTAMP,
  updated_by VARCHAR(32),
  updated_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS md_bom (
  id BIGINT PRIMARY KEY,
  parent_code VARCHAR(32) NOT NULL,
  import_batch VARCHAR(64) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_by VARCHAR(32),
  created_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS md_bom_item (
  id BIGINT PRIMARY KEY,
  bom_id BIGINT NOT NULL,
  child_code VARCHAR(32) NOT NULL,
  std_qty DECIMAL(18,4) NOT NULL,
  loss_rate DECIMAL(10,4) NOT NULL,
  effective_date DATE
);

CREATE TABLE IF NOT EXISTS md_price (
  id BIGINT PRIMARY KEY,
  target_type VARCHAR(16) NOT NULL,
  target_code VARCHAR(32) NOT NULL,
  material_code VARCHAR(32) NOT NULL,
  agree_price DECIMAL(18,6),
  floor_price DECIMAL(18,6),
  rebate_rule VARCHAR(64),
  valid_from DATE,
  valid_to DATE,
  status VARCHAR(16) NOT NULL
);

CREATE TABLE IF NOT EXISTS qc_standard (
  id BIGINT PRIMARY KEY,
  material_code VARCHAR(32),
  category VARCHAR(32),
  item_name VARCHAR(128) NOT NULL,
  sample_rule VARCHAR(256) NOT NULL,
  judge_std VARCHAR(256) NOT NULL,
  valid_from DATE,
  valid_to DATE,
  status VARCHAR(16) NOT NULL
);

CREATE TABLE IF NOT EXISTS pu_order (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL UNIQUE,
  supplier_code VARCHAR(32) NOT NULL,
  order_date DATE NOT NULL,
  delivery_date DATE NOT NULL,
  status VARCHAR(16) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  tax_rate DECIMAL(10,4) NOT NULL,
  remark VARCHAR(200),
  dept_code VARCHAR(32),
  created_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  updated_by VARCHAR(32),
  updated_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS pu_order_d (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  material_code VARCHAR(32) NOT NULL,
  qty DECIMAL(18,4) NOT NULL,
  price DECIMAL(18,6) NOT NULL,
  tax_price DECIMAL(18,6) NOT NULL,
  tax_amount DECIMAL(18,2) NOT NULL,
  arrived_qty DECIMAL(18,4) NOT NULL,
  UNIQUE (bill_no, line_no)
);

CREATE TABLE IF NOT EXISTS pu_arrival (
  id BIGINT PRIMARY KEY,
  arrival_no VARCHAR(32) NOT NULL UNIQUE,
  po_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  material_code VARCHAR(32) NOT NULL,
  qty DECIMAL(18,4) NOT NULL,
  batch_no VARCHAR(64),
  need_inspect BOOLEAN NOT NULL,
  inbound_bill_no VARCHAR(32),
  inspection_no VARCHAR(32),
  status VARCHAR(16) NOT NULL,
  created_by VARCHAR(32),
  created_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS sd_order (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL UNIQUE,
  customer_code VARCHAR(32) NOT NULL,
  order_date DATE NOT NULL,
  delivery_date DATE NOT NULL,
  price_policy VARCHAR(32),
  status VARCHAR(16) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  tax_rate DECIMAL(10,4) NOT NULL,
  remark VARCHAR(200),
  dept_code VARCHAR(32),
  created_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  updated_by VARCHAR(32),
  updated_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS sd_order_d (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  material_code VARCHAR(32) NOT NULL,
  qty DECIMAL(18,4) NOT NULL,
  price DECIMAL(18,6) NOT NULL,
  tax_price DECIMAL(18,6) NOT NULL,
  tax_amount DECIMAL(18,2) NOT NULL,
  shipped_qty DECIMAL(18,4) NOT NULL,
  returned_qty DECIMAL(18,4) NOT NULL,
  UNIQUE (bill_no, line_no)
);

CREATE TABLE IF NOT EXISTS wm_bill (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL UNIQUE,
  bill_type VARCHAR(8) NOT NULL,
  warehouse_code VARCHAR(32),
  counter_wh VARCHAR(32),
  partner_code VARCHAR(32),
  partner_type VARCHAR(16),
  source_bill VARCHAR(32),
  source_type VARCHAR(16),
  status VARCHAR(16) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  posting_no INT NOT NULL,
  remark VARCHAR(200),
  dept_code VARCHAR(32),
  created_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  audit_by VARCHAR(32),
  audit_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS wm_bill_d (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  material_code VARCHAR(32) NOT NULL,
  batch_no VARCHAR(64) NOT NULL,
  serial_no VARCHAR(64),
  qty DECIMAL(18,4) NOT NULL,
  price DECIMAL(18,6) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  warehouse_code VARCHAR(32),
  manual_flag BOOLEAN NOT NULL,
  book_qty DECIMAL(18,4),
  UNIQUE (bill_no, line_no)
);

CREATE TABLE IF NOT EXISTS wm_balance (
  id BIGINT PRIMARY KEY,
  material_code VARCHAR(32) NOT NULL,
  warehouse_code VARCHAR(32) NOT NULL,
  batch_no VARCHAR(64) NOT NULL,
  on_hand DECIMAL(18,4) NOT NULL,
  locked_qty DECIMAL(18,4) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  version INT NOT NULL,
  updated_at TIMESTAMP,
  UNIQUE (material_code, warehouse_code, batch_no)
);

CREATE TABLE IF NOT EXISTS wm_ledger (
  id BIGINT PRIMARY KEY,
  material_code VARCHAR(32) NOT NULL,
  warehouse_code VARCHAR(32) NOT NULL,
  batch_no VARCHAR(64) NOT NULL,
  bill_type VARCHAR(8) NOT NULL,
  direction VARCHAR(8) NOT NULL,
  qty DECIMAL(18,4) NOT NULL,
  price DECIMAL(18,6) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  balance_qty DECIMAL(18,4) NOT NULL,
  balance_amount DECIMAL(18,2) NOT NULL,
  source_bill VARCHAR(40) NOT NULL,
  source_line INT NOT NULL,
  posting_no INT NOT NULL,
  partner_code VARCHAR(32),
  occurred_at TIMESTAMP NOT NULL,
  UNIQUE (source_bill, source_line, direction, warehouse_code, posting_no)
);

CREATE TABLE IF NOT EXISTS wm_lock (
  id BIGINT PRIMARY KEY,
  source_bill VARCHAR(32) NOT NULL,
  source_line INT NOT NULL,
  batch_no VARCHAR(64) NOT NULL,
  material_code VARCHAR(32) NOT NULL,
  warehouse_code VARCHAR(32) NOT NULL,
  qty DECIMAL(18,4) NOT NULL,
  status VARCHAR(16) NOT NULL,
  expire_at TIMESTAMP,
  created_at TIMESTAMP,
  UNIQUE (source_bill, source_line, batch_no)
);

CREATE TABLE IF NOT EXISTS wm_batch_status (
  material_code VARCHAR(32) NOT NULL,
  batch_no VARCHAR(64) NOT NULL,
  status VARCHAR(16) NOT NULL,
  inspection_no VARCHAR(32),
  PRIMARY KEY (material_code, batch_no)
);

CREATE TABLE IF NOT EXISTS wm_batch_flow (
  id BIGINT PRIMARY KEY,
  batch_no VARCHAR(64) NOT NULL,
  serial_no VARCHAR(64),
  direction VARCHAR(8) NOT NULL,
  source_bill VARCHAR(40),
  source_type VARCHAR(16),
  dest_bill VARCHAR(40),
  qty DECIMAL(18,4) NOT NULL,
  partner_code VARCHAR(32),
  occurred_at TIMESTAMP NOT NULL,
  breakpoint_flag BOOLEAN NOT NULL,
  remark VARCHAR(256)
);

CREATE INDEX IF NOT EXISTS idx_flow_batch_time ON wm_batch_flow (batch_no, occurred_at);
CREATE INDEX IF NOT EXISTS idx_ledger_time ON wm_ledger (occurred_at, material_code, warehouse_code);
CREATE INDEX IF NOT EXISTS idx_ledger_mat ON wm_ledger (material_code, warehouse_code, batch_no, occurred_at);

CREATE TABLE IF NOT EXISTS wm_serial (
  serial_no VARCHAR(64) PRIMARY KEY,
  material_code VARCHAR(32) NOT NULL,
  batch_no VARCHAR(64),
  location VARCHAR(64),
  status VARCHAR(16) NOT NULL,
  updated_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS pr_order (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL UNIQUE,
  product_code VARCHAR(32) NOT NULL,
  qty DECIMAL(18,4) NOT NULL,
  start_date DATE,
  end_date DATE,
  source_type VARCHAR(16) NOT NULL,
  source_bill VARCHAR(32),
  status VARCHAR(16) NOT NULL,
  finished_qty DECIMAL(18,4) NOT NULL,
  inbound_qty DECIMAL(18,4) NOT NULL,
  over_report_rate DECIMAL(10,4) NOT NULL,
  remark VARCHAR(200),
  dept_code VARCHAR(32),
  created_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  updated_by VARCHAR(32),
  updated_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS pr_order_op (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL,
  op_no VARCHAR(16) NOT NULL,
  op_name VARCHAR(64) NOT NULL,
  plan_qty DECIMAL(18,4) NOT NULL,
  good_qty DECIMAL(18,4) NOT NULL,
  bad_qty DECIMAL(18,4) NOT NULL,
  UNIQUE (bill_no, op_no)
);

CREATE TABLE IF NOT EXISTS pr_work_report (
  id BIGINT PRIMARY KEY,
  report_no VARCHAR(32) NOT NULL UNIQUE,
  order_no VARCHAR(32) NOT NULL,
  op_no VARCHAR(16) NOT NULL,
  good_qty DECIMAL(18,4) NOT NULL,
  bad_qty DECIMAL(18,4) NOT NULL,
  work_hours DECIMAL(10,2),
  worker_code VARCHAR(32) NOT NULL,
  team_code VARCHAR(32),
  report_mode VARCHAR(16) NOT NULL,
  source_type VARCHAR(16) NOT NULL,
  status VARCHAR(16) NOT NULL,
  withdraw_reason VARCHAR(200),
  created_by VARCHAR(32),
  created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_report_order ON pr_work_report (order_no, op_no);

CREATE TABLE IF NOT EXISTS pr_work_report_d (
  id BIGINT PRIMARY KEY,
  report_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  good_qty DECIMAL(18,4) NOT NULL,
  bad_qty DECIMAL(18,4) NOT NULL,
  serial_no VARCHAR(64),
  UNIQUE (report_no, line_no)
);

CREATE TABLE IF NOT EXISTS qc_inspection (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL UNIQUE,
  inspect_type VARCHAR(8) NOT NULL,
  source_bill VARCHAR(32),
  material_code VARCHAR(32) NOT NULL,
  batch_no VARCHAR(64),
  qty DECIMAL(18,4),
  conclusion VARCHAR(16) NOT NULL,
  reason VARCHAR(200),
  authorized BOOLEAN NOT NULL,
  status VARCHAR(16) NOT NULL,
  dept_code VARCHAR(32),
  created_by VARCHAR(32),
  created_at TIMESTAMP,
  judged_by VARCHAR(32),
  judged_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS qc_inspection_d (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  item_name VARCHAR(128) NOT NULL,
  sample_rule VARCHAR(256),
  judge_std VARCHAR(256),
  measured_value VARCHAR(128),
  result_flag VARCHAR(16),
  UNIQUE (bill_no, line_no)
);

CREATE TABLE IF NOT EXISTS fi_ar_ap (
  id BIGINT PRIMARY KEY,
  direction VARCHAR(8) NOT NULL,
  partner_code VARCHAR(32) NOT NULL,
  source_bill VARCHAR(32) NOT NULL,
  bill_date DATE NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  settled_amount DECIMAL(18,2) NOT NULL,
  due_date DATE NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  UNIQUE (source_bill, direction)
);

CREATE TABLE IF NOT EXISTS fi_payment (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL UNIQUE,
  direction VARCHAR(8) NOT NULL,
  partner_code VARCHAR(32) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  used_amount DECIMAL(18,2) NOT NULL,
  settle_method VARCHAR(32),
  pay_date DATE NOT NULL,
  status VARCHAR(16) NOT NULL,
  audit1_by VARCHAR(32),
  audit2_by VARCHAR(32),
  dept_code VARCHAR(32),
  remark VARCHAR(200),
  created_by VARCHAR(32),
  created_at TIMESTAMP,
  updated_at TIMESTAMP,
  version INT NOT NULL,
  deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS fi_settlement (
  id BIGINT PRIMARY KEY,
  settle_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  direction VARCHAR(8) NOT NULL,
  ar_ap_id BIGINT NOT NULL,
  payment_no VARCHAR(32) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  settle_date DATE NOT NULL,
  status VARCHAR(16) NOT NULL,
  reason VARCHAR(200),
  operator_account VARCHAR(32),
  created_at TIMESTAMP,
  UNIQUE (settle_no, line_no)
);

CREATE TABLE IF NOT EXISTS bc_label (
  id BIGINT PRIMARY KEY,
  code_value VARCHAR(128) NOT NULL UNIQUE,
  label_type VARCHAR(16) NOT NULL,
  biz_json CLOB NOT NULL,
  status VARCHAR(16) NOT NULL,
  print_count INT NOT NULL,
  order_no VARCHAR(32),
  op_no VARCHAR(16),
  file_path VARCHAR(512),
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_change_log (
  id BIGINT PRIMARY KEY,
  object_key VARCHAR(64) NOT NULL,
  change_text VARCHAR(500) NOT NULL,
  operator_account VARCHAR(32),
  created_at TIMESTAMP NOT NULL
);

ALTER TABLE sys_login_log ADD COLUMN IF NOT EXISTS device VARCHAR(256);
ALTER TABLE md_supplier ADD COLUMN IF NOT EXISTS category VARCHAR(32);
ALTER TABLE md_supplier ADD COLUMN IF NOT EXISTS grade VARCHAR(16);
ALTER TABLE md_supplier ADD COLUMN IF NOT EXISTS blacklist BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE md_supplier ADD COLUMN IF NOT EXISTS qualify_note VARCHAR(256);
ALTER TABLE md_customer ADD COLUMN IF NOT EXISTS grade VARCHAR(16);
ALTER TABLE md_customer ADD COLUMN IF NOT EXISTS reconcile_info VARCHAR(256);
ALTER TABLE md_material ADD COLUMN IF NOT EXISTS safety_stock DECIMAL(18,4) DEFAULT 0 NOT NULL;
ALTER TABLE md_material ADD COLUMN IF NOT EXISTS max_stock DECIMAL(18,4) DEFAULT 0 NOT NULL;
ALTER TABLE md_material ADD COLUMN IF NOT EXISTS ref_price DECIMAL(18,6);
ALTER TABLE pr_work_report ADD COLUMN IF NOT EXISTS remark VARCHAR(200);
ALTER TABLE pr_work_report ADD COLUMN IF NOT EXISTS audit_status VARCHAR(16) DEFAULT 'PENDING' NOT NULL;

CREATE TABLE IF NOT EXISTS sys_captcha (
  id VARCHAR(40) PRIMARY KEY,
  code VARCHAR(8) NOT NULL,
  expire_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_pwd_reset (
  id BIGINT PRIMARY KEY,
  account VARCHAR(32) NOT NULL,
  reset_code VARCHAR(16) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS md_location (
  id BIGINT PRIMARY KEY,
  warehouse_code VARCHAR(32) NOT NULL,
  code VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  status VARCHAR(16) NOT NULL,
  UNIQUE (warehouse_code, code)
);

CREATE TABLE IF NOT EXISTS md_routing (
  id BIGINT PRIMARY KEY,
  product_code VARCHAR(32) NOT NULL,
  op_no VARCHAR(16) NOT NULL,
  op_name VARCHAR(64) NOT NULL,
  UNIQUE (product_code, op_no)
);

CREATE TABLE IF NOT EXISTS pu_request (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL UNIQUE,
  dept_code VARCHAR(32),
  need_date DATE,
  status VARCHAR(16) NOT NULL,
  remark VARCHAR(200),
  po_no VARCHAR(32),
  created_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS pu_request_d (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  material_code VARCHAR(32) NOT NULL,
  qty DECIMAL(18,4) NOT NULL
);

CREATE TABLE IF NOT EXISTS sd_quote (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL UNIQUE,
  customer_code VARCHAR(32) NOT NULL,
  quote_date DATE NOT NULL,
  valid_to DATE,
  amount DECIMAL(18,2) NOT NULL,
  status VARCHAR(16) NOT NULL,
  so_no VARCHAR(32),
  created_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS sd_quote_d (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32) NOT NULL,
  line_no INT NOT NULL,
  material_code VARCHAR(32) NOT NULL,
  qty DECIMAL(18,4) NOT NULL,
  price DECIMAL(18,6) NOT NULL
);

CREATE TABLE IF NOT EXISTS qc_disposition (
  id BIGINT PRIMARY KEY,
  inspection_no VARCHAR(32) NOT NULL,
  action_name VARCHAR(16) NOT NULL,
  reason VARCHAR(200),
  created_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS fi_pay_plan (
  id BIGINT PRIMARY KEY,
  bill_no VARCHAR(32),
  partner_code VARCHAR(32) NOT NULL,
  direction VARCHAR(8) NOT NULL,
  source_bill VARCHAR(32),
  plan_date DATE NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  status VARCHAR(16) NOT NULL,
  remark VARCHAR(200),
  created_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL
);

ALTER TABLE fi_pay_plan ADD COLUMN IF NOT EXISTS bill_no VARCHAR(32);
ALTER TABLE fi_pay_plan ADD COLUMN IF NOT EXISTS source_bill VARCHAR(32);
