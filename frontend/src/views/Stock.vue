<template>
  <div class="page">
    <el-tabs>
      <el-tab-pane label="出入库单据">
        <div class="toolbar">
          <el-select v-model="billType" clearable placeholder="类型" style="width: 140px" @change="billPager.reset">
            <el-option v-for="item in types" :key="item" :label="item" :value="item" />
          </el-select>
          <el-button @click="billPager.reset">查询</el-button>
        </div>
        <el-table :data="billPager.rows" border>
          <el-table-column prop="billNo" label="单号" width="180" /><el-table-column prop="billType" label="类型" width="80" />
          <el-table-column prop="warehouseCode" label="仓库" /><el-table-column prop="partnerCode" label="往来编码" width="110" /><el-table-column prop="partnerName" label="往来名称" />
          <el-table-column prop="amount" label="金额" /><el-table-column prop="status" label="状态" />
          <el-table-column label="操作" width="220">
            <template #default="{ row }">
              <el-button link @click="act(row, 'SUBMIT')">提交</el-button>
              <el-button link @click="audit(row)">审核记账</el-button>
              <el-button link @click="show(row)">明细</el-button>
            </template>
          </el-table-column>
        </el-table>
        <PageBar :pager="billPager" @change="billPager.load" />
        <el-table v-if="lines.length" :data="lines" border style="margin-top: 12px">
          <el-table-column prop="lineNo" label="行" width="60" /><el-table-column prop="materialCode" label="物料" />
          <el-table-column prop="batchNo" label="批号" /><el-table-column prop="serialNo" label="序列号" />
          <el-table-column prop="qty" label="数量" /><el-table-column prop="price" label="单价" />
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="调拨与盘点">
        <el-form inline>
          <el-form-item label="调出"><el-input v-model="tf.from" /></el-form-item>
          <el-form-item label="调入"><el-input v-model="tf.to" /></el-form-item>
          <el-form-item label="物料"><el-input v-model="tf.material" /></el-form-item>
          <el-form-item label="批号"><el-input v-model="tf.batch" /></el-form-item>
          <el-form-item label="数量"><el-input v-model="tf.qty" /></el-form-item>
          <el-button type="primary" @click="transfer">生成调拨单</el-button>
        </el-form>
        <el-form inline>
          <el-form-item label="仓库"><el-input v-model="pd.wh" /></el-form-item>
          <el-form-item label="物料"><el-input v-model="pd.material" /></el-form-item>
          <el-form-item label="批号"><el-input v-model="pd.batch" /></el-form-item>
          <el-form-item label="实盘"><el-input v-model="pd.qty" /></el-form-item>
          <el-button @click="count">生成盘点单</el-button>
        </el-form>
        <p class="hint">调拨审核后两仓总量保持平衡。盘点审核后按实盘数量调整库存。</p>
      </el-tab-pane>
      <el-tab-pane label="即时库存">
        <div class="toolbar">
          <el-input v-model="q.material" placeholder="物料" style="width: 140px" />
          <el-input v-model="q.wh" placeholder="仓库" style="width: 140px" />
          <el-button type="primary" @click="balancePager.reset">查询</el-button>
        </div>
        <el-table :data="balancePager.rows" border>
          <el-table-column prop="materialCode" label="物料" /><el-table-column prop="warehouseCode" label="仓库" />
          <el-table-column prop="batchNo" label="批号" /><el-table-column prop="onHand" label="现存" />
          <el-table-column prop="lockedQty" label="锁定" /><el-table-column prop="availableQty" label="可用" />
        </el-table>
        <PageBar :pager="balancePager" @change="balancePager.load" />
      </el-tab-pane>
      <el-tab-pane label="库位与预警">
        <el-table :data="locationPager.rows" border>
          <el-table-column prop="warehouseCode" label="仓库" /><el-table-column prop="code" label="库位" /><el-table-column prop="name" label="名称" />
        </el-table>
        <PageBar :pager="locationPager" />
        <el-table :data="warningPager.rows" border style="margin-top: 12px">
          <el-table-column prop="materialCode" label="物料" /><el-table-column prop="materialName" label="名称" />
          <el-table-column prop="onHand" label="现存" /><el-table-column prop="safetyStock" label="安全库存" />
          <el-table-column prop="maxStock" label="上限" /><el-table-column prop="warning" label="预警" />
        </el-table>
        <PageBar :pager="warningPager" />
      </el-tab-pane>
      <el-tab-pane label="收发明细">
        <div class="toolbar">
          <el-date-picker v-model="period" type="daterange" value-format="YYYY-MM-DD" />
          <el-button type="primary" @click="ledgerPager.reset">查询</el-button>
        </div>
        <el-table :data="ledgerPager.rows" border>
          <el-table-column prop="occurredAt" label="时间" width="180" /><el-table-column prop="materialCode" label="物料" />
          <el-table-column prop="billType" label="类型" /><el-table-column prop="direction" label="方向" />
          <el-table-column prop="qty" label="数量" /><el-table-column prop="balanceQty" label="结存" />
          <el-table-column prop="sourceBill" label="来源单据" />
        </el-table>
        <PageBar :pager="ledgerPager" @change="ledgerPager.load" />
      </el-tab-pane>
      <el-tab-pane label="收发汇总">
        <div class="toolbar">
          <el-date-picker v-model="period" type="daterange" value-format="YYYY-MM-DD" />
          <el-button type="primary" @click="sumPager.reset">查询</el-button>
          <el-button @click="exp">导出</el-button>
        </div>
        <el-table :data="sumPager.rows" border>
          <el-table-column prop="materialCode" label="物料" /><el-table-column prop="warehouseCode" label="仓库" />
          <el-table-column prop="beginQty" label="期初" /><el-table-column prop="inQty" label="入库" />
          <el-table-column prop="outQty" label="出库" /><el-table-column prop="endQty" label="期末" />
          <el-table-column prop="endAmount" label="期末金额" />
        </el-table>
        <PageBar :pager="sumPager" @change="sumPager.load" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useLocalPager, useServerPager } from '../pager'
const types = ['WI', 'WO', 'MI', 'PI', 'RI', 'TF', 'PD']
const lines = ref([]); const locations = ref([]); const warnings = ref([])
const locationPager = useLocalPager(locations)
const warningPager = useLocalPager(warnings)
const billType = ref(''); const period = ref(['2026-12-01', '2026-12-31'])
const q = reactive({ material: '', wh: '' })
const billPager = useServerPager((pageNum, pageSize) => {
  const type = billType.value ? `&billType=${billType.value}` : ''
  return http.get(`/api/wm/bill?orgCode=HQ&dateFrom=2026-01-01&dateTo=2026-12-31&pageNum=${pageNum}&pageSize=${pageSize}${type}`)
})
const balancePager = useServerPager((pageNum, pageSize) => http.get(`/api/wm/stock/balance?orgCode=HQ&materialCode=${q.material}&warehouseCode=${q.wh}&pageNum=${pageNum}&pageSize=${pageSize}`))
const ledgerPager = useServerPager((pageNum, pageSize) => http.get(`/api/wm/ledger?periodFrom=${period.value[0]}&periodTo=${period.value[1]}&pageNum=${pageNum}&pageSize=${pageSize}`))
const sumPager = useServerPager((pageNum, pageSize) => http.get(`/api/wm/summary?periodFrom=${period.value[0]}&periodTo=${period.value[1]}&pageNum=${pageNum}&pageSize=${pageSize}`))
const tf = reactive({ from: 'WH01', to: 'WH07', material: 'M-1023', batch: '期初', qty: '1' })
const pd = reactive({ wh: 'WH01', material: 'M-1023', batch: '期初', qty: '1' })
onMounted(async () => {
  await billPager.load()
  await balancePager.load()
  locations.value = await http.get('/api/wm/location')
  const warn = await http.get('/api/wm/warnings')
  warnings.value = [
    ...(warn.lowStock || []).map((row) => ({ ...row, materialName: row.name, warning: '低于安全库存' })),
    ...(warn.overStock || []).map((row) => ({ ...row, materialName: row.name, warning: '超过库存上限' })),
    ...(warn.staleStock || []).map((row) => ({ ...row, materialName: row.materialCode, warning: '呆滞物料' }))
  ]
})
async function run(work) { try { const data = await work(); ElMessage.success(data?.billNo ? data.billNo : '已完成'); await billPager.load(); return data } catch (e) { ElMessage.error(e.message) } }
function act(row, action) { run(() => http.post('/api/sdp/bill/action', { billType: row.billType, billNo: row.billNo, action, reason: '处理' })) }
function audit(row) { run(() => http.post(`/api/wm/bill/${row.billNo}/audit`)) }
async function show(row) { lines.value = (await http.get('/api/wm/bill/' + row.billNo)).items }
function transfer() { run(() => http.post('/api/wm/transfer', { warehouseCode: tf.from, counterWh: tf.to, items: [{ materialCode: tf.material, batchNo: tf.batch, qty: tf.qty }] })) }
function count() { run(() => http.post('/api/wm/count', { warehouseCode: pd.wh, items: [{ materialCode: pd.material, batchNo: pd.batch, qty: pd.qty }] })) }
async function exp() {
  const task = await http.post('/api/report/export/stock', { periodFrom: period.value[0], periodTo: period.value[1] })
  ElMessage.success('导出任务 ' + task.taskId)
}
</script>
