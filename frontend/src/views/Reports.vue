<template>
  <div class="page">
    <div class="toolbar">
      <el-select v-model="kind" style="width: 240px" @change="load">
        <el-option v-for="item in kinds" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <el-button @click="load">查询</el-button>
      <el-button @click="print">打印</el-button>
    </div>
    <el-table :data="rows" border>
      <el-table-column v-for="col in cols" :key="col" :prop="col" :label="labels[col] || col" />
    </el-table>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import http from '../api'
const kinds = [
  { id: 'purchase-detail', name: '采购明细表' },
  { id: 'supplier-supply', name: '供应商供货统计' },
  { id: 'price-trend', name: '物料采购价格' },
  { id: 'sales-detail', name: '销售明细表' },
  { id: 'customer-rank', name: '客户销售排行' },
  { id: 'sales-margin', name: '销售毛利统计' },
  { id: 'rebate', name: '返利台账' },
  { id: 'ar-detail', name: '应收明细' },
  { id: 'ap-detail', name: '应付明细' },
  { id: 'balance', name: '往来余额表' },
  { id: 'mo-progress', name: '生产工单进度' },
  { id: 'issue-detail', name: '领料明细' },
  { id: 'prod-inbound', name: '生产入库明细' },
  { id: 'qc-stat', name: '检验统计表' },
  { id: 'defect', name: '不良品分析' },
  { id: 'incoming-defect', name: '来料不良统计' },
  { id: 'worker-stat', name: '员工报工统计' }
]
const labels = {
  billNo: '单号', supplierCode: '供应商', customerCode: '客户', orderDate: '日期', amount: '金额', status: '状态',
  billCount: '单据数', materialCode: '物料', price: '单价', salesAmount: '销售金额', costAmount: '成本金额', marginAmount: '毛利',
  targetCode: '对象', rebateRule: '返利规则', partnerCode: '往来单位', sourceBill: '来源单', settledAmount: '已结金额',
  dueDate: '到期日', openAmount: '未结金额', direction: '方向', productCode: '产品', qty: '数量', finishedQty: '完工',
  inboundQty: '入库', warehouseCode: '仓库', inspectType: '检验类型', conclusion: '结论', workerCode: '报工人',
  goodQty: '合格', badQty: '不合格', workHours: '工时'
}
const kind = ref('purchase-detail')
const rows = ref([])
const cols = computed(() => rows.value[0] ? Object.keys(rows.value[0]) : [])
onMounted(load)
async function load() { rows.value = await http.get('/api/report/biz/' + kind.value) }
function print() { window.print() }
</script>
