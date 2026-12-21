<template>
  <div class="page">
    <el-tabs>
      <el-tab-pane label="采购申请">
        <el-form inline>
          <el-form-item label="物料"><el-input v-model="request.materialCode" /></el-form-item>
          <el-form-item label="数量"><el-input v-model="request.qty" /></el-form-item>
          <el-form-item label="需求日"><el-date-picker v-model="request.needDate" value-format="YYYY-MM-DD" /></el-form-item>
          <el-button type="primary" @click="saveRequest">保存申请</el-button>
        </el-form>
        <el-table :data="requests" border>
          <el-table-column prop="billNo" label="申请号" /><el-table-column prop="status" label="状态" /><el-table-column prop="poNo" label="订单" />
          <el-table-column label="操作" width="240">
            <template #default="{ row }">
              <el-button link @click="requestAct(row, 'SUBMIT')">提交</el-button>
              <el-button link @click="requestAct(row, 'AUDIT')">审核</el-button>
              <el-button link @click="toPo(row)">生成订单</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="供应商档案">
        <div class="toolbar"><el-button type="primary" @click="supplierVisible = true">新增供应商</el-button><el-button @click="load">刷新</el-button></div>
        <el-table :data="suppliers" border>
          <el-table-column prop="code" label="编码" width="120" /><el-table-column prop="name" label="名称" />
          <el-table-column prop="supplyScope" label="供货范围" /><el-table-column prop="settleMethod" label="结算方式" width="120" />
          <el-table-column prop="accountDays" label="账期" width="80" /><el-table-column prop="contactName" label="联系人" />
          <el-table-column prop="category" label="分类" /><el-table-column prop="grade" label="评级" />
          <el-table-column prop="blacklist" label="黑名单" /><el-table-column prop="status" label="状态" width="100" />
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="采购订单">
        <div class="toolbar"><el-button type="primary" @click="orderVisible = true">新建订单</el-button></div>
        <el-table :data="orders" border>
          <el-table-column prop="billNo" label="单号" width="180" /><el-table-column prop="supplierCode" label="供应商" />
          <el-table-column prop="orderDate" label="下单日期" /><el-table-column prop="amount" label="含税金额" />
          <el-table-column prop="status" label="状态" width="120" />
          <el-table-column label="操作" width="280">
            <template #default="{ row }">
              <el-button link @click="act('PO', row.billNo, 'SUBMIT')">提交</el-button>
              <el-button link @click="act('PO', row.billNo, 'AUDIT')">审核</el-button>
              <el-button link @click="pick(row)">到货</el-button>
              <el-button link @click="act('PO', row.billNo, 'CLOSE')">关闭</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="采购价格">
        <div class="toolbar"><el-button type="primary" @click="priceVisible = true">维护协议价</el-button></div>
        <el-table :data="prices" border>
          <el-table-column prop="targetCode" label="供应商" /><el-table-column prop="materialCode" label="物料" />
          <el-table-column prop="agreePrice" label="协议价" /><el-table-column prop="status" label="状态" />
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="到货接收">
        <el-form inline>
          <el-form-item label="订单"><el-input v-model="arrival.poNo" /></el-form-item>
          <el-form-item label="行号"><el-input v-model="arrival.lineNo" /></el-form-item>
          <el-form-item label="数量"><el-input v-model="arrival.qty" /></el-form-item>
          <el-form-item label="批号"><el-input v-model="arrival.batchNo" /></el-form-item>
          <el-button type="primary" @click="arrive">登记到货</el-button>
        </el-form>
        <el-table :data="arrivals" border>
          <el-table-column prop="arrivalNo" label="到货号" /><el-table-column prop="poNo" label="订单" />
          <el-table-column prop="materialCode" label="物料" /><el-table-column prop="qty" label="数量" />
          <el-table-column prop="inboundBillNo" label="入库单" /><el-table-column prop="inspectionNo" label="检验单" />
          <el-table-column prop="status" label="状态" />
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="supplierVisible" title="供应商" width="520px">
      <el-form label-width="90px">
        <el-form-item label="编码"><el-input v-model="supplier.code" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="supplier.name" /></el-form-item>
        <el-form-item label="供货范围"><el-input v-model="supplier.supplyScope" /></el-form-item>
        <el-form-item label="结算方式"><el-input v-model="supplier.settleMethod" /></el-form-item>
        <el-form-item label="账期"><el-input v-model="supplier.accountDays" /></el-form-item>
        <el-form-item label="联系人"><el-input v-model="supplier.contactName" /></el-form-item>
        <el-form-item label="电话"><el-input v-model="supplier.phone" /></el-form-item>
        <el-form-item label="分类"><el-input v-model="supplier.category" /></el-form-item>
        <el-form-item label="评级"><el-input v-model="supplier.grade" /></el-form-item>
        <el-form-item label="资质"><el-input v-model="supplier.qualifyNote" /></el-form-item>
        <el-form-item label="黑名单"><el-switch v-model="supplier.blacklist" /></el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="saveSupplier">保存</el-button></template>
    </el-dialog>
    <el-dialog v-model="orderVisible" title="采购订单" width="560px">
      <el-form label-width="90px">
        <el-form-item label="供应商"><el-input v-model="order.supplierCode" /></el-form-item>
        <el-form-item label="下单日期"><el-date-picker v-model="order.orderDate" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="交货期"><el-date-picker v-model="order.deliveryDate" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="物料"><el-input v-model="order.materialCode" /></el-form-item>
        <el-form-item label="数量"><el-input v-model="order.qty" /></el-form-item>
        <el-form-item label="未税单价"><el-input v-model="order.price" /></el-form-item>
        <el-form-item label="授权原因"><el-input v-model="order.authReason" placeholder="超协议价时由管理员填写" /></el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="saveOrder">保存草稿</el-button></template>
    </el-dialog>
    <el-dialog v-model="priceVisible" title="协议价" width="480px">
      <el-form label-width="90px">
        <el-form-item label="供应商"><el-input v-model="price.targetCode" /></el-form-item>
        <el-form-item label="物料"><el-input v-model="price.materialCode" /></el-form-item>
        <el-form-item label="协议价"><el-input v-model="price.agreePrice" /></el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="savePrice">保存</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'

const suppliers = ref([])
const orders = ref([])
const prices = ref([])
const arrivals = ref([])
const requests = ref([])
const request = reactive({ materialCode: 'WL0001', qty: '10', needDate: '2026-12-28' })
const supplierVisible = ref(false)
const orderVisible = ref(false)
const priceVisible = ref(false)
const supplier = reactive({ code: '', name: '', supplyScope: '', settleMethod: 'MONTH', accountDays: 30, contactName: '', phone: '', category: '', grade: '', qualifyNote: '', blacklist: false, status: 'ENABLED' })
const order = reactive({ supplierCode: 'GYS0001', orderDate: '2026-12-21', deliveryDate: '2026-12-28', materialCode: 'WL0001', qty: '10', price: '10', authReason: '' })
const price = reactive({ targetCode: 'GYS0001', materialCode: 'WL0001', agreePrice: '10' })
const arrival = reactive({ poNo: '', lineNo: 1, qty: '10', batchNo: 'RM-C' })

onMounted(load)
async function load() {
  suppliers.value = await http.get('/api/md/suppliers?orgCode=HQ')
  const page = await http.get('/api/pu/order?orgCode=HQ&dateFrom=2026-01-01&dateTo=2026-12-31')
  orders.value = page.list
  prices.value = (await http.get('/api/md/prices?orgCode=HQ')).filter((row) => row.targetType === 'SUPPLIER')
  arrivals.value = await http.get('/api/pu/arrival?orgCode=HQ&dateFrom=2026-01-01')
  requests.value = await http.get('/api/pu/request')
}
async function saveRequest() {
  try {
    await http.post('/api/pu/request', { needDate: request.needDate, items: [{ materialCode: request.materialCode, qty: request.qty }] })
    ElMessage.success('申请已保存')
    await load()
  } catch (error) { ElMessage.error(error.message) }
}
async function requestAct(row, action) {
  try { await http.post(`/api/pu/request/${row.billNo}/action`, { action }); ElMessage.success('已处理'); await load() } catch (error) { ElMessage.error(error.message) }
}
async function toPo(row) {
  try {
    const data = await http.post(`/api/pu/request/${row.billNo}/order`, { supplierCode: 'GYS0001', orderDate: '2026-12-21', deliveryDate: '2026-12-28' })
    ElMessage.success('已生成订单 ' + data.orderNo)
    await load()
  } catch (error) { ElMessage.error(error.message) }
}
async function run(work) {
  try { await work(); ElMessage.success('已完成'); await load() } catch (error) { ElMessage.error(error.message) }
}
function saveSupplier() { run(() => http.post('/api/md/suppliers', supplier)); supplierVisible.value = false }
function saveOrder() {
  run(() => http.post('/api/pu/order', {
    supplierCode: order.supplierCode, orderDate: order.orderDate, deliveryDate: order.deliveryDate, authReason: order.authReason || undefined,
    items: [{ materialCode: order.materialCode, qty: order.qty, price: order.price }]
  }))
  orderVisible.value = false
}
function savePrice() {
  run(() => http.post('/api/md/prices', { targetType: 'SUPPLIER', targetCode: price.targetCode, materialCode: price.materialCode, agreePrice: price.agreePrice }))
  priceVisible.value = false
}
function act(billType, billNo, action) { run(() => http.post('/api/sdp/bill/action', { billType, billNo, action, reason: action === 'CLOSE' ? undefined : '处理' })) }
function pick(row) { arrival.poNo = row.billNo }
function arrive() {
  run(() => http.post('/api/pu/arrival', { poNo: arrival.poNo, items: [{ lineNo: Number(arrival.lineNo), qty: arrival.qty, batchNo: arrival.batchNo }] }))
}
</script>
