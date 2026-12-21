<template>
  <div class="page">
    <div class="cards">
      <el-card v-for="card in cards" :key="card.key" shadow="never">
        <div class="hint">{{ card.label }}</div>
        <div class="num">{{ card.value }}</div>
      </el-card>
    </div>
    <el-tabs v-model="tab">
      <el-tab-pane label="待办任务" name="todo">
        <div class="toolbar">
          <el-select v-model="todoStatus" clearable placeholder="状态" style="width: 140px" @change="loadTodo">
            <el-option label="待处理" value="OPEN" /><el-option label="已办" value="DONE" />
          </el-select>
          <el-button @click="loadTodo">刷新</el-button>
        </div>
        <el-table :data="todos" border>
          <el-table-column prop="title" label="事项" />
          <el-table-column prop="billType" label="类型" width="100" />
          <el-table-column prop="billNo" label="单号" width="180" />
          <el-table-column prop="status" label="状态" width="100" />
          <el-table-column label="处理" width="120">
            <template #default="{ row }"><el-button link type="primary" @click="go(row)">打开</el-button></template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="消息通知" name="msg">
        <div class="toolbar"><el-input v-model="keyword" placeholder="检索" style="width: 220px" /><el-button @click="loadMsg">查询</el-button></div>
        <el-table :data="messages" border>
          <el-table-column prop="title" label="标题" width="220" />
          <el-table-column prop="content" label="内容" />
          <el-table-column prop="readFlag" label="已读" width="80" />
          <el-table-column label="操作" width="100">
            <template #default="{ row }"><el-button link @click="read(row)">标为已读</el-button></template>
          </el-table-column>
        </el-table>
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
        <p class="hint">流程为系统预置，这里只查看路径，不提供修改入口。</p>
      </el-tab-pane>
      <el-tab-pane label="个人设置" name="pref">
        <el-form label-width="120px" style="max-width: 520px">
          <el-form-item label="每页条数"><el-input-number v-model="pref.pageSize" :min="5" :max="100" /></el-form-item>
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
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'

const router = useRouter()
const tab = ref('todo')
const cards = ref([])
const todos = ref([])
const messages = ref([])
const flow = ref([])
const todoStatus = ref('OPEN')
const keyword = ref('')
const billType = ref('PO')
const billNo = ref('')
const pref = reactive({ pageSize: 20, subscribe: 'ALL', remindMode: 'SITE', columnsJson: '["todo","message","ar","ap","stock","report"]' })
const jump = { PO: '/pu', SO: '/sd', MO: '/pr', WI: '/wm', WO: '/wm', MI: '/wm', PI: '/wm', RI: '/wm', TF: '/wm', PD: '/wm', QC: '/qc', SK: '/fi', FK: '/fi' }

onMounted(async () => {
  const data = await http.get('/api/info/indicators')
  cards.value = [
    { key: 'todo', label: '待办', value: data.todo },
    { key: 'message', label: '未读消息', value: data.message },
    { key: 'ar', label: '应收未核销', value: data.arAmount },
    { key: 'ap', label: '应付未核销', value: data.apAmount },
    { key: 'stock', label: '库存金额', value: data.stockAmount },
    { key: 'report', label: '今日报工', value: data.todayReport }
  ]
  const saved = await http.get('/api/sys/pref')
  Object.assign(pref, saved)
  await loadTodo()
  await loadMsg()
})

async function loadTodo() {
  const query = todoStatus.value ? `?status=${todoStatus.value}&dateFrom=2026-01-01` : '?dateFrom=2026-01-01'
  todos.value = await http.get('/api/info/todos' + query)
}
async function loadMsg() {
  messages.value = await http.get('/api/info/messages' + (keyword.value ? `?keyword=${encodeURIComponent(keyword.value)}` : ''))
}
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
</script>

<style scoped>
.cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: 12px; }
.num { font-size: 22px; font-weight: 700; color: #14324f; margin-top: 6px; word-break: break-all; }
</style>
