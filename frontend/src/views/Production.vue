<template>
  <div class="page">
    <el-tabs>
      <el-tab-pane label="生产订单">
        <div class="toolbar"><el-button type="primary" @click="visible = true">手工创建</el-button></div>
        <el-table :data="orderPager.rows" border>
          <el-table-column prop="billNo" label="单号" width="180" /><el-table-column prop="productCode" label="产品" />
          <el-table-column prop="qty" label="数量" /><el-table-column prop="finishedQty" label="完工" />
          <el-table-column prop="inboundQty" label="已入库" /><el-table-column prop="status" label="状态" />
          <el-table-column label="操作" width="300">
            <template #default="{ row }">
              <el-button link @click="act(row.billNo, 'SUBMIT')">下达</el-button>
              <el-button link @click="act(row.billNo, 'AUDIT')">审核</el-button>
              <el-button link @click="issue(row)">发料</el-button>
              <el-button link @click="openIn(row)">入库</el-button>
            </template>
          </el-table-column>
        </el-table>
        <PageBar :pager="orderPager" @change="orderPager.load" />
        <el-table v-if="ops.length" :data="ops" border style="margin-top: 12px">
          <el-table-column prop="opNo" label="工序" /><el-table-column prop="opName" label="名称" />
          <el-table-column prop="planQty" label="计划" /><el-table-column prop="goodQty" label="合格" />
          <el-table-column prop="opStatus" label="进度" />
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="工艺路线">
        <el-table :data="routingPager.rows" border>
          <el-table-column prop="productCode" label="产品" /><el-table-column prop="opNo" label="工序" />
          <el-table-column prop="opName" label="名称" /><el-table-column prop="stdHours" label="工时" />
        </el-table>
        <PageBar :pager="routingPager" />
      </el-tab-pane>
      <el-tab-pane label="物料清单">
        <el-table :data="bomPager.rows" border>
          <el-table-column prop="parentCode" label="父项" /><el-table-column prop="childCode" label="子项" />
          <el-table-column prop="stdQty" label="用量" /><el-table-column prop="lossRate" label="损耗率" />
          <el-table-column prop="importBatch" label="导入批次" />
        </el-table>
        <PageBar :pager="bomPager" />
        <p class="hint">发料数量 = 用量 ×（1 + 损耗率）× 订单数量。清单按同一产品全量替换导入。</p>
      </el-tab-pane>
    </el-tabs>
    <el-dialog v-model="visible" title="生产订单" width="520px">
      <el-form label-width="90px">
        <el-form-item label="产品"><el-input v-model="form.productCode" /></el-form-item>
        <el-form-item label="数量"><el-input v-model="form.qty" /></el-form-item>
        <el-form-item label="开工"><el-date-picker v-model="form.startDate" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="完工"><el-date-picker v-model="form.endDate" value-format="YYYY-MM-DD" /></el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="create">保存</el-button></template>
    </el-dialog>
    <el-dialog v-model="inVisible" title="生产入库" width="480px">
      <el-form label-width="90px">
        <el-form-item label="数量"><el-input v-model="inbound.qty" /></el-form-item>
        <el-form-item label="批号"><el-input v-model="inbound.batchNo" /></el-form-item>
        <el-form-item label="序列号"><el-input v-model="inbound.serials" placeholder="逗号分隔，个数等于数量" /></el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="doIn">生成入库单</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useLocalPager, useServerPager } from '../pager'
const ops = ref([]); const boms = ref([]); const routing = ref([]); const visible = ref(false); const inVisible = ref(false)
const routingPager = useLocalPager(routing)
const bomPager = useLocalPager(boms)
const orderPager = useServerPager((pageNum, pageSize) => http.get(`/api/pr/order?orgCode=HQ&dateFrom=2026-01-01&pageNum=${pageNum}&pageSize=${pageSize}`))
const form = reactive({ productCode: 'A-204', qty: '2', startDate: '2026-12-21', endDate: '2026-12-25' })
const inbound = reactive({ billNo: '', qty: '2', batchNo: '', serials: '' })
onMounted(load)
async function load() {
  await orderPager.load()
  boms.value = await http.get('/api/md/boms?orgCode=HQ')
  routing.value = await http.get('/api/md/routing?productCode=A-204')
}
async function run(work) { try { const data = await work(); ElMessage.success(data?.billNo || data?.orderNo || '已完成'); await load() } catch (e) { ElMessage.error(e.message) } }
function create() {
  run(() => http.post('/api/pr/order', { ...form, sourceType: 'MANUAL', ops: [{ opNo: '10', opName: '装配' }, { opNo: '20', opName: '检验' }] }))
  visible.value = false
}
function act(billNo, action) { run(async () => { await http.post('/api/sdp/bill/action', { billType: 'MO', billNo, action }); ops.value = (await http.get('/api/pr/order/' + billNo)).ops }) }
function issue(row) { run(() => http.post(`/api/pr/order/${row.billNo}/issue`, {})) }
function openIn(row) { inbound.billNo = row.billNo; inVisible.value = true }
function doIn() {
  const serials = inbound.serials.split(',').map((s) => s.trim()).filter(Boolean)
  run(() => http.post(`/api/pr/order/${inbound.billNo}/inbound`, { qty: inbound.qty, batchNo: inbound.batchNo, serials }))
  inVisible.value = false
}
</script>
