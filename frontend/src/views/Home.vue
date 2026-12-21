<template>
  <div class="page">
    <div class="cards">
      <el-card v-for="card in cards" :key="card.key" shadow="never">
        <div class="hint">{{ card.label }}</div>
        <div class="num" :ref="rememberNum">{{ card.value }}</div>
      </el-card>
    </div>
    <div class="toolbar">
      <el-button @click="$router.push('/pu')">采购单</el-button>
      <el-button @click="$router.push('/sd')">销售单</el-button>
      <el-button @click="$router.push('/pr')">生产工单</el-button>
      <el-button @click="$router.push('/qc')">质检单</el-button>
      <el-button @click="$router.push('/rp')">经营报表</el-button>
    </div>
    <el-row :gutter="12">
      <el-col :span="12">
        <el-card shadow="never" header="月度购销趋势" class="fill">
          <div v-for="row in trend" :key="row.month" class="trend">
            <span class="month">{{ row.month }}</span>
            <div class="tracks">
              <div class="track"><div class="bar buy" :style="{ width: pct(row.purchase, trendMax) }"></div><em>{{ row.purchase }}</em></div>
              <div class="track"><div class="bar sell" :style="{ width: pct(row.sales, trendMax) }"></div><em>{{ row.sales }}</em></div>
            </div>
          </div>
          <p class="hint">蓝条为采购金额，绿条为销售金额。当前范围：{{ scope === 'COMPANY' ? '全公司' : '本人' }}</p>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never" header="检验结论占比" class="fill">
          <div class="defect-list">
            <div v-for="row in defects" :key="row.name" class="barline">
              <span>{{ row.name || '未判定' }}</span>
              <div class="track grow"><div class="bar sell tall" :style="{ width: pct(row.cnt, defectMax) }"></div></div>
              <b>{{ row.cnt }}</b>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>
    <el-row :gutter="12" style="margin-top: 12px">
      <el-col :span="8">
        <el-card shadow="never" header="供应商采购金额" class="fill">
          <el-table :data="supplierTop" border size="small">
            <el-table-column prop="supplierCode" label="编号" width="64" /><el-table-column prop="supplierName" label="供应商名称" min-width="120" /><el-table-column prop="amount" label="金额" width="100" />
          </el-table>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never" header="热销产品" class="fill">
          <el-table :data="hotProducts" border size="small">
            <el-table-column prop="materialCode" label="物料" /><el-table-column prop="qty" label="出库数量" />
          </el-table>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never" header="未回款订单" class="fill">
          <el-table :data="unpaidOrders" border size="small">
            <el-table-column prop="billNo" label="订单" width="118" /><el-table-column prop="customerCode" label="编码" width="64" /><el-table-column prop="customerName" label="客户名称" min-width="120" /><el-table-column prop="amount" label="金额" width="88" />
          </el-table>
        </el-card>
      </el-col>
    </el-row>
    <el-card shadow="never" header="工序报工进度" style="margin-top: 12px">
      <el-table :data="opPager.rows" border size="small">
        <el-table-column prop="billNo" label="工单" /><el-table-column prop="opNo" label="工序" />
        <el-table-column prop="opName" label="名称" />        <el-table-column prop="planQty" label="计划" /><el-table-column prop="goodQty" label="合格" />
      </el-table>
      <PageBar :pager="opPager" />
    </el-card>
    <el-card shadow="never" header="预警">
      <el-table :data="warningPager.rows" border size="small">
        <el-table-column prop="kind" label="类型" width="120" />
        <el-table-column prop="text" label="内容" />
      </el-table>
      <PageBar :pager="warningPager" />
    </el-card>
    <el-tabs v-model="tab">
      <el-tab-pane label="待办任务" name="todo">
        <div class="toolbar">
          <el-select v-model="todoStatus" clearable placeholder="状态" style="width: 140px" @change="reloadTodo">
            <el-option label="待处理" value="OPEN" /><el-option label="已办" value="DONE" />
          </el-select>
          <el-button @click="reloadTodo">刷新</el-button>
        </div>
        <el-table :data="todoPager.rows" border>
          <el-table-column prop="title" label="事项" />
          <el-table-column prop="billType" label="类型" width="100" />
          <el-table-column prop="billNo" label="单号" width="180" />
          <el-table-column prop="status" label="状态" width="100" />
          <el-table-column label="处理" width="120">
            <template #default="{ row }"><el-button link type="primary" @click="go(row)">打开</el-button></template>
          </el-table-column>
        </el-table>
        <PageBar :pager="todoPager" />
      </el-tab-pane>
      <el-tab-pane label="消息通知" name="msg">
        <div class="toolbar"><el-input v-model="keyword" placeholder="检索" style="width: 220px" /><el-button @click="reloadMsg">查询</el-button></div>
        <el-table :data="msgPager.rows" border>
          <el-table-column prop="title" label="标题" width="220" />
          <el-table-column prop="content" label="内容" />
          <el-table-column prop="readFlag" label="已读" width="80" />
          <el-table-column label="操作" width="100">
            <template #default="{ row }"><el-button link @click="read(row)">标为已读</el-button></template>
          </el-table-column>
        </el-table>
        <PageBar :pager="msgPager" />
      </el-tab-pane>
      <el-tab-pane label="流程查看" name="flow">
        <div class="toolbar">
          <el-input v-model="billType" placeholder="单据类型，如 PO" style="width: 160px" />
          <el-input v-model="billNo" placeholder="单据号" style="width: 220px" />
          <el-button type="primary" @click="loadFlow">查看</el-button>
        </div>
        <el-table :data="flow" border>
          <el-table-column prop="nodeNo" label="节点" width="80" />
          <el-table-column prop="nodeName" label="名称" />
          <el-table-column prop="roleCode" label="处理角色" />
          <el-table-column prop="handlerAccount" label="处理人" />
          <el-table-column prop="status" label="状态" />
          <el-table-column prop="actedAt" label="时间" />
        </el-table>
        <p class="hint">流程节点可在系统管理中调整名称和处理角色。</p>
      </el-tab-pane>
      <el-tab-pane label="个人设置" name="pref">
        <el-form label-width="120px" style="max-width: 520px">
          <el-form-item label="每页条数">
            <el-select v-model="pref.pageSize" style="width: 120px">
              <el-option :value="20" label="20" /><el-option :value="50" label="50" /><el-option :value="100" label="100" />
            </el-select>
          </el-form-item>
          <el-form-item label="订阅范围"><el-input v-model="pref.subscribe" /></el-form-item>
          <el-form-item label="提醒方式">
            <el-select v-model="pref.remindMode"><el-option label="站内" value="SITE" /><el-option label="不提醒" value="NONE" /></el-select>
          </el-form-item>
          <el-button type="primary" @click="savePref">保存</el-button>
        </el-form>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useLocalPager } from '../pager'

const router = useRouter()
const tab = ref('todo')
const cards = ref([])
const numEls = []
let numObserver = null
const todos = ref([])
const messages = ref([])
const flow = ref([])
const todoStatus = ref('OPEN')
const keyword = ref('')
const billType = ref('PO')
const billNo = ref('')
const pref = reactive({ pageSize: 20, subscribe: 'ALL', remindMode: 'SITE', columnsJson: '["todo","message","ar","ap","stock","report"]' })
const trend = ref([])
const defects = ref([])
const warnings = ref([])
const scope = ref('SELF')
const supplierTop = ref([])
const hotProducts = ref([])
const unpaidOrders = ref([])
const opProgress = ref([])
const todoPager = useLocalPager(todos)
const msgPager = useLocalPager(messages)
const warningPager = useLocalPager(warnings)
const opPager = useLocalPager(opProgress)
let trendMax = 1
let defectMax = 1
const jump = { PO: '/pu', SO: '/sd', MO: '/pr', WI: '/wm', WO: '/wm', MI: '/wm', PI: '/wm', RI: '/wm', TF: '/wm', PD: '/wm', QC: '/qc', SK: '/fi', FK: '/fi' }

function rememberNum(el) {
  if (el && !numEls.includes(el)) numEls.push(el)
}
function fitNums() {
  for (const el of numEls) {
    el.style.fontSize = '22px'
    let size = 22
    while (el.scrollWidth > el.clientWidth && size > 12) {
      size -= 1
      el.style.fontSize = size + 'px'
    }
  }
}
onMounted(async () => {
  const data = await http.get('/api/info/dashboard')
  scope.value = data.scope
  trend.value = data.trend || []
  defects.value = data.defectShare || []
  trendMax = Math.max(1, ...trend.value.flatMap((row) => [Number(row.purchase), Number(row.sales)]))
  defectMax = Math.max(1, ...defects.value.map((row) => Number(row.cnt)))
  supplierTop.value = data.supplierTop || []
  hotProducts.value = data.hotProducts || []
  unpaidOrders.value = data.unpaidOrders || []
  opProgress.value = data.opProgress || []
  warnings.value = [
    ...(data.overdueAr || []).map((row) => ({ kind: '超期应收', text: `${row.partnerCode} ${row.partnerName || ''} ${row.sourceBill} 未收 ${row.openAmount}` })),
    ...(data.lowStock || []).map((row) => ({ kind: '低于安全库存', text: `${row.materialCode} ${row.name} 现存 ${row.onHand}，安全库存 ${row.safetyStock}` })),
    ...(data.overStock || []).map((row) => ({ kind: '超过库存上限', text: `${row.materialCode} ${row.name} 现存 ${row.onHand}，上限 ${row.maxStock}` })),
    ...(data.staleStock || []).map((row) => ({ kind: '呆滞物料', text: `${row.materialCode} ${row.warehouseCode} ${row.batchNo} 现存 ${row.onHand}` }))
  ]
  cards.value = [
    { key: 'ar', label: '本期应收', value: data.arTotal },
    { key: 'arr', label: '已收金额', value: data.arReceived },
    { key: 'aro', label: '待收金额', value: data.arOpen },
    { key: 'ap', label: '本期应付', value: data.apTotal },
    { key: 'app', label: '已付金额', value: data.apPaid },
    { key: 'apo', label: '待付金额', value: data.apOpen },
    { key: 'po', label: '本月采购订单', value: data.poCount },
    { key: 'pin', label: '采购入库金额', value: data.purchaseInAmount },
    { key: 'pop', label: '待审核采购单', value: data.poPending },
    { key: 'so', label: '本月销售订单', value: data.soCount },
    { key: 'sout', label: '销售出库金额', value: data.salesOutAmount },
    { key: 'rebate', label: '返利统计', value: data.rebateAmount },
    { key: 'stock', label: '库存金额', value: data.stockAmount },
    { key: 'sqty', label: '库存数量', value: data.stockQty },
    { key: 'mo', label: '在制生产单', value: data.moOpen },
    { key: 'fin', label: '完工数量', value: data.todayFinished },
    { key: 'issue', label: '待发料工单', value: data.moWaitIssue },
    { key: 'qc', label: '今日检验', value: data.qcToday },
    { key: 'qcr', label: '不合格品', value: data.qcReject },
    { key: 'todo', label: '待办', value: data.todo },
    { key: 'msg', label: '未读消息', value: data.unread }
  ]
  const saved = await http.get('/api/sys/pref')
  Object.assign(pref, saved)
  if (![20, 50, 100].includes(Number(pref.pageSize))) pref.pageSize = 20
  await loadTodo()
  await loadMsg()
  await nextTick()
  fitNums()
  numObserver = new ResizeObserver(fitNums)
  const board = document.querySelector('.cards')
  if (board) numObserver.observe(board)
})
onBeforeUnmount(() => { if (numObserver) numObserver.disconnect() })

async function loadTodo() {
  const query = todoStatus.value ? `?status=${todoStatus.value}&dateFrom=2026-01-01` : '?dateFrom=2026-01-01'
  todos.value = await http.get('/api/info/todos' + query)
}
async function reloadTodo() { todoPager.page = 1; await loadTodo() }
async function loadMsg() {
  messages.value = await http.get('/api/info/messages' + (keyword.value ? `?keyword=${encodeURIComponent(keyword.value)}` : ''))
}
async function reloadMsg() { msgPager.page = 1; await loadMsg() }
async function read(row) {
  await http.post(`/api/info/messages/${row.id}/read`)
  ElMessage.success('已标记')
  await loadMsg()
}
async function loadFlow() {
  flow.value = await http.get(`/api/info/flow/${billType.value}/${billNo.value}`)
}
async function savePref() {
  await http.put('/api/sys/pref', pref)
  ElMessage.success('已按当前用户保存')
}
function go(row) { router.push(jump[row.billType] || '/home') }
function pct(value, max) { return Math.max(2, Math.round(Number(value || 0) / max * 100)) + '%' }
</script>

<style scoped>
.cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: 12px; }
.num { font-size: 22px; font-weight: 700; color: #14324f; margin-top: 6px; white-space: nowrap; overflow: hidden; line-height: 1.2; }
.el-row { align-items: stretch; }
.fill { height: 100%; display: flex; flex-direction: column; }
.fill :deep(.el-card__body) { flex: 1; }
.barline, .trend { display: flex; align-items: center; gap: 8px; margin: 8px 0; }
.barline span, .month { width: 88px; flex: none; color: #52606d; font-size: 12px; }
.defect-list { height: 100%; min-height: 280px; display: flex; flex-direction: column; justify-content: space-evenly; }
.bar.tall { height: 16px; }
.tracks, .track { flex: 1; min-width: 0; }
.track { display: flex; align-items: center; gap: 8px; margin: 3px 0; }
.track em, .barline b { flex: none; font-style: normal; font-weight: 600; color: #14324f; font-size: 12px; min-width: 72px; text-align: right; }
.bar { height: 10px; border-radius: 4px; }
.buy { background: #3b82c4; }
.sell { background: #2f9e6b; }
.fill :deep(.el-table .cell) { white-space: normal; line-height: 1.35; }
</style>
