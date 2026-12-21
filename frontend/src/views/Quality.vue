<template>
  <div class="page">
    <el-tabs>
      <el-tab-pane label="检验标准">
        <el-table :data="standardPager.rows" border>
          <el-table-column prop="category" label="类别" /><el-table-column prop="materialCode" label="物料" />
          <el-table-column prop="itemName" label="项目" /><el-table-column prop="sampleRule" label="抽样" />
          <el-table-column prop="judgeStd" label="判定标准" />
        </el-table>
        <PageBar :pager="standardPager" />
      </el-tab-pane>
      <el-tab-pane label="检验单">
        <div class="toolbar">
            <el-select v-model="type" clearable placeholder="类型" style="width: 140px" @change="reload">
            <el-option label="来料 IQ" value="IQ" /><el-option label="产品 PQ" value="PQ" />
            <el-option label="库存 SK" value="SK" /><el-option label="退货 RT" value="RT" /><el-option label="发货 OQ" value="OQ" />
          </el-select>
          <el-button type="primary" @click="createVisible = true">新建</el-button>
        </div>
        <el-table :data="rowPager.rows" border>
          <el-table-column prop="billNo" label="单号" width="180" /><el-table-column prop="inspectType" label="类型" />
          <el-table-column prop="materialCode" label="物料" /><el-table-column prop="sourceBill" label="来源" />
          <el-table-column prop="conclusion" label="结论" /><el-table-column prop="status" label="状态" />
          <el-table-column label="操作" width="220">
            <template #default="{ row }">
              <el-button link @click="judge(row, 'PASS')">合格</el-button>
              <el-button link @click="judge(row, 'REJECT')">不合格</el-button>
              <el-button link @click="auth(row)">让步授权</el-button>
              <el-button link @click="dispose(row, 'REVIEW')">评审</el-button>
              <el-button link @click="dispose(row, 'REWORK')">返工</el-button>
              <el-button link @click="dispose(row, 'RETURN')">退货</el-button>
              <el-button link @click="dispose(row, 'SCRAP')">报废</el-button>
            </template>
          </el-table-column>
        </el-table>
        <PageBar :pager="rowPager" />
      </el-tab-pane>
      <el-tab-pane label="批号追溯">
        <div class="toolbar"><el-input v-model="batchNo" placeholder="批号" style="width: 200px" /><el-button type="primary" @click="trace">查询</el-button></div>
        <el-table :data="flowPager.rows" border>
          <el-table-column prop="occurredAt" label="时间" width="180" /><el-table-column prop="direction" label="方向" />
          <el-table-column prop="sourceBill" label="来源" /><el-table-column prop="destBill" label="去向" />
          <el-table-column prop="qty" label="数量" /><el-table-column prop="breakpointFlag" label="断点" />
          <el-table-column prop="remark" label="说明" />
        </el-table>
        <PageBar :pager="flowPager" />
      </el-tab-pane>
      <el-tab-pane label="序列号追溯">
        <div class="toolbar"><el-input v-model="serialNo" placeholder="序列号" style="width: 200px" /><el-button type="primary" @click="traceSerial">查询</el-button></div>
        <el-descriptions v-if="serial" border :column="2">
          <el-descriptions-item label="物料">{{ serial.materialCode }}</el-descriptions-item>
          <el-descriptions-item label="批号">{{ serial.batchNo }}</el-descriptions-item>
          <el-descriptions-item label="位置">{{ serial.location }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ serial.status }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="serialPager.rows" border style="margin-top: 12px">
          <el-table-column prop="occurredAt" label="时间" /><el-table-column prop="direction" label="方向" />
          <el-table-column prop="sourceBill" label="来源" /><el-table-column prop="destBill" label="去向" />
        </el-table>
        <PageBar :pager="serialPager" />
      </el-tab-pane>
    </el-tabs>
    <el-dialog v-model="createVisible" title="检验单" width="480px">
      <el-form label-width="90px">
        <el-form-item label="类型"><el-select v-model="form.inspectType"><el-option label="库存检验" value="SK" /><el-option label="发货检验" value="OQ" /></el-select></el-form-item>
        <el-form-item label="物料"><el-input v-model="form.materialCode" /></el-form-item>
        <el-form-item label="批号"><el-input v-model="form.batchNo" /></el-form-item>
        <el-form-item label="来源单"><el-input v-model="form.sourceBill" /></el-form-item>
        <el-form-item label="数量"><el-input v-model="form.qty" /></el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="create">提交</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useLocalPager } from '../pager'
const standards = ref([]); const rows = ref([]); const flow = ref([]); const serialFlow = ref([]); const serial = ref(null)
const standardPager = useLocalPager(standards)
const rowPager = useLocalPager(rows)
const flowPager = useLocalPager(flow)
const serialPager = useLocalPager(serialFlow)
const type = ref(''); const batchNo = ref(''); const serialNo = ref(''); const createVisible = ref(false)
const form = reactive({ inspectType: 'SK', materialCode: 'A-204', batchNo: '', sourceBill: '', qty: '1' })
onMounted(load)
async function load() {
  standards.value = await http.get('/api/qc/standards?orgCode=HQ')
  rows.value = await http.get('/api/qc/inspection?orgCode=HQ' + (type.value ? `&inspectType=${type.value}` : ''))
}
async function reload() { rowPager.page = 1; await load() }
async function run(work) { try { await work(); ElMessage.success('已完成'); await load() } catch (e) { ElMessage.error(e.message) } }
function judge(row, conclusion) { run(() => http.post(`/api/qc/inspection/${row.billNo}/conclusion`, { conclusion, reason: conclusion === 'REJECT' ? '不合格' : undefined })) }
function auth(row) { run(() => http.post(`/api/qc/inspection/${row.billNo}/authorize`, { reason: '让步接收' })) }
function dispose(row, action) { run(() => http.post(`/api/qc/inspection/${row.billNo}/dispose`, { action, reason: action })) }
function create() { run(() => http.post('/api/qc/inspection', form)); createVisible.value = false }
async function trace() {
  const data = await http.get('/api/qc/trace?batchNo=' + batchNo.value)
  flow.value = data.flow
}
async function traceSerial() {
  const data = await http.get('/api/qc/trace?serialNo=' + serialNo.value)
  serial.value = data.serial
  serialFlow.value = data.flow
}
</script>
