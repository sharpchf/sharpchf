<template>
  <div class="page">
    <el-tabs>
      <el-tab-pane label="应收应付">
        <div class="toolbar">
          <el-select v-model="direction" clearable placeholder="方向" style="width: 120px" @change="reloadAr">
            <el-option label="应收" value="AR" /><el-option label="应付" value="AP" />
          </el-select>
        </div>
        <el-table :data="arapPager.rows" border>
          <el-table-column prop="direction" label="方向" width="80" /><el-table-column prop="partnerCode" label="往来编码" width="110" /><el-table-column prop="partnerName" label="往来名称" />
          <el-table-column prop="sourceBill" label="来源单据" /><el-table-column prop="amount" label="金额" />
          <el-table-column prop="settledAmount" label="已核销" /><el-table-column prop="dueDate" label="到期日" />
          <el-table-column prop="status" label="状态" />
        </el-table>
        <PageBar :pager="arapPager" />
      </el-tab-pane>
      <el-tab-pane label="收付款与核销">
        <el-form inline>
          <el-form-item label="方向"><el-select v-model="pay.direction" style="width: 120px"><el-option label="收款" value="IN" /><el-option label="付款" value="OUT" /></el-select></el-form-item>
          <el-form-item label="往来单位"><el-input v-model="pay.partnerCode" /></el-form-item>
          <el-form-item label="金额"><el-input v-model="pay.amount" /></el-form-item>
          <el-form-item label="日期"><el-date-picker v-model="pay.payDate" value-format="YYYY-MM-DD" /></el-form-item>
          <el-button type="primary" @click="createPay">保存草稿</el-button>
        </el-form>
        <el-table :data="payPager.rows" border>
          <el-table-column prop="billNo" label="单号" width="160" /><el-table-column prop="direction" label="方向" />
          <el-table-column prop="partnerCode" label="往来编码" width="110" /><el-table-column prop="partnerName" label="往来名称" /><el-table-column prop="amount" label="金额" />
          <el-table-column prop="usedAmount" label="已用" /><el-table-column prop="status" label="状态" />
          <el-table-column label="操作" width="220">
            <template #default="{ row }">
              <el-button link @click="payAct(row, 'SUBMIT')">提交</el-button>
              <el-button link @click="payAct(row, 'AUDIT')">审核</el-button>
              <el-button link @click="auto(row)">自动核销</el-button>
            </template>
          </el-table-column>
        </el-table>
        <PageBar :pager="payPager" />
      </el-tab-pane>
      <el-tab-pane label="收付款计划">
        <el-form inline>
          <el-form-item label="方向"><el-select v-model="plan.direction" style="width: 100px"><el-option label="应收" value="AR" /><el-option label="应付" value="AP" /></el-select></el-form-item>
          <el-form-item label="往来"><el-input v-model="plan.partnerCode" /></el-form-item>
          <el-form-item label="来源单"><el-input v-model="plan.sourceBill" /></el-form-item>
          <el-form-item label="日期"><el-date-picker v-model="plan.planDate" value-format="YYYY-MM-DD" /></el-form-item>
          <el-form-item label="金额"><el-input v-model="plan.amount" /></el-form-item>
          <el-button type="primary" @click="savePlan">保存计划</el-button>
        </el-form>
        <el-table :data="planPager.rows" border>
          <el-table-column prop="billNo" label="计划号" /><el-table-column prop="direction" label="方向" />
          <el-table-column prop="partnerCode" label="往来编码" width="110" /><el-table-column prop="partnerName" label="往来名称" /><el-table-column prop="sourceBill" label="来源单" />
          <el-table-column prop="planDate" label="计划日" /><el-table-column prop="amount" label="金额" />
          <el-table-column prop="overdue" label="超期" />
        </el-table>
        <PageBar :pager="planPager" />
      </el-tab-pane>
      <el-tab-pane label="结算对账">
        <el-form inline>
          <el-form-item label="往来单位"><el-input v-model="partner" /></el-form-item>
          <el-button type="primary" @click="statement">生成对账单</el-button>
        </el-form>
        <el-descriptions v-if="sheet" border :column="2">
          <el-descriptions-item label="期初">{{ sheet.beginAmount }}</el-descriptions-item>
          <el-descriptions-item label="本期增加">{{ sheet.increaseAmount }}</el-descriptions-item>
          <el-descriptions-item label="本期减少">{{ sheet.decreaseAmount }}</el-descriptions-item>
          <el-descriptions-item label="期末">{{ sheet.endAmount }}</el-descriptions-item>
          <el-descriptions-item label="本期返利">{{ sheet.rebateAmount }}</el-descriptions-item>
        </el-descriptions>
      </el-tab-pane>
      <el-tab-pane label="账龄分析">
        <el-button type="primary" @click="aging">按今天统计</el-button>
        <el-table :data="agePager.rows" border>
          <el-table-column prop="partnerCode" label="往来编码" width="110" /><el-table-column prop="partnerName" label="往来名称" /><el-table-column prop="direction" label="方向" />
          <el-table-column prop="d30" label="30天以内" /><el-table-column prop="d60" label="31至60天" />
          <el-table-column prop="d90" label="61至90天" />          <el-table-column prop="d90p" label="90天以上" />
        </el-table>
        <PageBar :pager="agePager" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useLocalPager } from '../pager'
const araps = ref([]); const payments = ref([]); const ages = ref([]); const sheet = ref(null); const plans = ref([])
const arapPager = useLocalPager(araps)
const payPager = useLocalPager(payments)
const planPager = useLocalPager(plans)
const agePager = useLocalPager(ages)
const plan = reactive({ direction: 'AR', partnerCode: 'C001', sourceBill: '', planDate: '2026-12-31', amount: '100.00' })
const direction = ref(''); const partner = ref('C001')
const pay = reactive({ direction: 'IN', partnerCode: 'C001', amount: '100.00', payDate: '2026-12-21', settleMethod: 'CASH' })
onMounted(async () => { await loadAr(); await loadPay(); plans.value = await http.get('/api/fi/pay-plan') })
async function savePlan() {
  try {
    await http.post('/api/fi/pay-plan', plan)
    ElMessage.success('计划已保存')
    plans.value = await http.get('/api/fi/pay-plan')
  } catch (error) { ElMessage.error(error.message) }
}
async function loadAr() { araps.value = await http.get('/api/fi/arap?orgCode=HQ' + (direction.value ? `&direction=${direction.value}` : '')) }
async function reloadAr() { arapPager.page = 1; await loadAr() }
async function loadPay() { payments.value = await http.get('/api/fi/payment?orgCode=HQ') }
async function run(work) { try { await work(); ElMessage.success('已完成'); await loadAr(); await loadPay() } catch (e) { ElMessage.error(e.message) } }
function createPay() { run(() => http.post('/api/fi/payment', pay)) }
function payAct(row, action) { run(() => http.post(`/api/fi/payment/${row.billNo}/action`, { action })) }
function auto(row) { run(() => http.post('/api/fi/settlement/auto', { paymentNo: row.billNo })) }
async function statement() {
  const list = await http.get(`/api/fi/statement?partnerCode=${partner.value}&periodFrom=2026-12-01&periodTo=2026-12-31`)
  sheet.value = list[0]
}
async function aging() { ages.value = await http.get('/api/fi/aging?statDate=2026-12-21') }
</script>
