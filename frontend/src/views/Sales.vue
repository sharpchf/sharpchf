<template>
  <div class="page">
    <el-tabs>
      <el-tab-pane label="客户档案">
        <div class="toolbar"><el-button type="primary" @click="openCustomer()">新增客户</el-button></div>
        <el-table :data="customerPager.rows" border>
          <el-table-column prop="code" label="编码" /><el-table-column prop="name" label="名称" />
          <el-table-column prop="creditLimit" label="信用额度" /><el-table-column prop="accountDays" label="账期" />
          <el-table-column prop="grade" label="等级" /><el-table-column prop="pricePolicy" label="价格政策" />
          <el-table-column label="状态" width="90"><template #default="{ row }">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</template></el-table-column>
          <el-table-column label="操作" width="90">
            <template #default="{ row }"><el-button link type="primary" @click="openCustomer(row)">修改</el-button></template>
          </el-table-column>
        </el-table>
        <PageBar :pager="customerPager" />
      </el-tab-pane>
      <el-tab-pane label="销售报价">
        <el-form inline>
          <el-form-item label="客户"><el-input v-model="quote.customerCode" /></el-form-item>
          <el-form-item label="物料"><el-input v-model="quote.materialCode" /></el-form-item>
          <el-form-item label="数量"><el-input v-model="quote.qty" /></el-form-item>
          <el-form-item label="单价"><el-input v-model="quote.price" /></el-form-item>
          <el-button type="primary" @click="saveQuote">保存报价</el-button>
        </el-form>
        <el-table :data="quotePager.rows" border>
          <el-table-column prop="billNo" label="报价号" /><el-table-column prop="customerCode" label="客户编码" width="110" /><el-table-column prop="customerName" label="客户名称" />
          <el-table-column prop="amount" label="含税金额" /><el-table-column prop="status" label="状态" /><el-table-column prop="soNo" label="订单" />
          <el-table-column label="操作" width="220">
            <template #default="{ row }">
              <el-button link @click="quoteAct(row, 'SUBMIT')">提交</el-button>
              <el-button link @click="quoteAct(row, 'AUDIT')">审核</el-button>
              <el-button link @click="toSo(row)">转订单</el-button>
            </template>
          </el-table-column>
        </el-table>
        <PageBar :pager="quotePager" />
      </el-tab-pane>
      <el-tab-pane label="销售订单">
        <div class="toolbar"><el-button type="primary" @click="orderVisible = true">新建订单</el-button></div>
        <el-table :data="orderPager.rows" border>
          <el-table-column prop="billNo" label="单号" width="180" /><el-table-column prop="customerCode" label="客户编码" width="110" /><el-table-column prop="customerName" label="客户名称" />
          <el-table-column prop="amount" label="含税金额" /><el-table-column prop="status" label="状态" />
          <el-table-column label="操作" width="320">
            <template #default="{ row }">
              <el-button link @click="act(row.billNo, 'SUBMIT')">提交</el-button>
              <el-button link @click="act(row.billNo, 'AUDIT')">审核</el-button>
              <el-button link @click="ship(row)">出库</el-button>
              <el-button link @click="make(row)">下达生产</el-button>
            </template>
          </el-table-column>
        </el-table>
        <PageBar :pager="orderPager" @change="orderPager.load" />
      </el-tab-pane>
      <el-tab-pane label="价格与返利">
        <el-table :data="pricePager.rows" border>
          <el-table-column prop="targetType" label="类型" /><el-table-column prop="targetCode" label="对象编码" width="110" /><el-table-column prop="targetName" label="对象名称" />
          <el-table-column prop="materialCode" label="物料" /><el-table-column prop="floorPrice" label="下限" />
          <el-table-column prop="agreePrice" label="协议价" /><el-table-column prop="rebateRule" label="返利规则" />
        </el-table>
        <PageBar :pager="pricePager" />
        <p class="hint">低于下限保存订单会被拒绝，管理员填写授权原因后可放行。返利按 RATE 比例显示在结算单。</p>
      </el-tab-pane>
      <el-tab-pane label="出库与退货">
        <el-form inline>
          <el-form-item label="订单"><el-input v-model="out.orderNo" /></el-form-item>
          <el-form-item label="数量"><el-input v-model="out.qty" /></el-form-item>
          <el-form-item label="序列号"><el-input v-model="out.serials" placeholder="逗号分隔" /></el-form-item>
          <el-button type="primary" @click="doShip">生成出库单</el-button>
        </el-form>
        <el-form inline>
          <el-form-item label="原出库单"><el-input v-model="ret.sourceBill" /></el-form-item>
          <el-form-item label="行号"><el-input v-model="ret.lineNo" /></el-form-item>
          <el-form-item label="数量"><el-input v-model="ret.qty" /></el-form-item>
          <el-button @click="doReturn">退货</el-button>
        </el-form>
      </el-tab-pane>
    </el-tabs>
    <el-dialog v-model="visible" :title="customerEditing ? '修改客户' : '新增客户'" width="520px">
      <el-form label-width="90px">
        <el-form-item label="编码"><el-input v-model="customer.code" :disabled="customerEditing" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="customer.name" /></el-form-item>
        <el-form-item label="信用额度"><el-input v-model="customer.creditLimit" /></el-form-item>
        <el-form-item label="账期"><el-input v-model="customer.accountDays" /></el-form-item>
        <el-form-item label="结算方式"><el-input v-model="customer.settleMethod" /></el-form-item>
        <el-form-item label="价格政策"><el-input v-model="customer.pricePolicy" /></el-form-item>
        <el-form-item label="联系人"><el-input v-model="customer.contactName" /></el-form-item>
        <el-form-item label="电话"><el-input v-model="customer.phone" /></el-form-item>
        <el-form-item label="等级"><el-input v-model="customer.grade" /></el-form-item>
        <el-form-item label="对账信息"><el-input v-model="customer.reconcileInfo" /></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="customer.status" style="width: 160px">
            <el-option label="启用" value="ENABLED" /><el-option label="停用" value="DISABLED" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="saveCustomer">保存</el-button></template>
    </el-dialog>
    <el-dialog v-model="orderVisible" title="销售订单" width="520px">
      <el-form label-width="90px">
        <el-form-item label="客户"><el-input v-model="order.customerCode" /></el-form-item>
        <el-form-item label="下单日期"><el-date-picker v-model="order.orderDate" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="交货期"><el-date-picker v-model="order.deliveryDate" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="物料"><el-input v-model="order.materialCode" /></el-form-item>
        <el-form-item label="数量"><el-input v-model="order.qty" /></el-form-item>
        <el-form-item label="未税单价"><el-input v-model="order.price" /></el-form-item>
        <el-form-item label="授权原因"><el-input v-model="order.authReason" /></el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="saveOrder">保存草稿</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useLocalPager, useServerPager } from '../pager'
const customers = ref([]); const prices = ref([]); const quotes = ref([])
const customerPager = useLocalPager(customers)
const quotePager = useLocalPager(quotes)
const pricePager = useLocalPager(prices)
const orderPager = useServerPager((pageNum, pageSize) => http.get(`/api/sd/order?orgCode=HQ&dateFrom=2026-01-01&dateTo=2026-12-31&pageNum=${pageNum}&pageSize=${pageSize}`))
const quote = reactive({ customerCode: 'C001', materialCode: 'A-204', qty: '2', price: '320.00' })
const visible = ref(false); const customerEditing = ref(false); const orderVisible = ref(false)
const customer = reactive({ code: '', name: '', creditLimit: '50000.00', accountDays: 30, settleMethod: 'MONTH', pricePolicy: 'STANDARD', contactName: '', phone: '', grade: '', reconcileInfo: '', status: 'ENABLED' })
const order = reactive({ customerCode: 'C001', orderDate: '2026-12-21', deliveryDate: '2026-12-30', materialCode: 'A-204', qty: '2', price: '320', authReason: '' })
const out = reactive({ orderNo: '', qty: '2', serials: '' })
const ret = reactive({ sourceBill: '', lineNo: 1, qty: '1' })
onMounted(load)
async function load() {
  customers.value = await http.get('/api/md/customers?orgCode=HQ')
  await orderPager.load()
  prices.value = (await http.get('/api/md/prices?orgCode=HQ')).filter((row) => row.targetType !== 'SUPPLIER')
  quotes.value = await http.get('/api/sd/quote')
}
async function saveQuote() {
  try {
    await http.post('/api/sd/quote', { customerCode: quote.customerCode, quoteDate: '2026-12-21', items: [{ materialCode: quote.materialCode, qty: quote.qty, price: quote.price }] })
    ElMessage.success('报价已保存'); await load()
  } catch (error) { ElMessage.error(error.message) }
}
async function quoteAct(row, action) {
  try { await http.post(`/api/sd/quote/${row.billNo}/action`, { action }); ElMessage.success('已处理'); await load() } catch (error) { ElMessage.error(error.message) }
}
async function toSo(row) {
  try {
    const data = await http.post(`/api/sd/quote/${row.billNo}/order`, { orderDate: '2026-12-21', deliveryDate: '2026-12-30' })
    ElMessage.success('已转订单 ' + data.orderNo); await load()
  } catch (error) { ElMessage.error(error.message) }
}
async function run(work) { try { const data = await work(); ElMessage.success(typeof data === 'string' ? data : '已完成'); await load(); return data } catch (e) { ElMessage.error(e.message) } }
function blankCustomer() {
  return { code: '', name: '', creditLimit: '50000.00', accountDays: 30, settleMethod: 'MONTH', pricePolicy: 'STANDARD', contactName: '', phone: '', grade: '', reconcileInfo: '', status: 'ENABLED' }
}
function openCustomer(row) {
  customerEditing.value = Boolean(row)
  Object.assign(customer, blankCustomer(), row ? {
    code: row.code,
    name: row.name || '',
    creditLimit: row.creditLimit,
    accountDays: row.accountDays,
    settleMethod: row.settleMethod || '',
    pricePolicy: row.pricePolicy || '',
    contactName: row.contactName || '',
    phone: row.phone || '',
    grade: row.grade || '',
    reconcileInfo: row.reconcileInfo || '',
    status: row.status || 'ENABLED'
  } : {})
  visible.value = true
}
async function saveCustomer() {
  try {
    await http.post('/api/md/customers', { ...customer })
    ElMessage.success(customerEditing.value ? '客户已修改' : '客户已保存')
    visible.value = false
    await load()
  } catch (error) { ElMessage.error(error.message) }
}
function saveOrder() {
  run(() => http.post('/api/sd/order', { customerCode: order.customerCode, orderDate: order.orderDate, deliveryDate: order.deliveryDate, authReason: order.authReason || undefined, items: [{ materialCode: order.materialCode, qty: order.qty, price: order.price }] }))
  orderVisible.value = false
}
function act(billNo, action) { run(() => http.post('/api/sdp/bill/action', { billType: 'SO', billNo, action })) }
function ship(row) { out.orderNo = row.billNo }
async function doShip() {
  const serials = out.serials.split(',').map((s) => s.trim()).filter(Boolean)
  const data = await run(() => http.post(`/api/sd/order/${out.orderNo}/outbound`, { items: [{ lineNo: 1, qty: out.qty, serials }] }))
  if (data?.billNo) ElMessage.info('出库单 ' + data.billNo + ' 已生成，请到库存管理提交并审核')
}
function make(row) { run(() => http.post(`/api/sd/order/${row.billNo}/production`)) }
function doReturn() { run(() => http.post('/api/sd/return', { sourceBill: ret.sourceBill, items: [{ lineNo: Number(ret.lineNo), qty: ret.qty }] })) }
</script>
