<template>
  <div class="page">
    <el-alert type="info" :closable="false" title="车间扫码请使用手机页面 #/m ，本页用于查询、补录和撤回。" />
    <el-form inline>
      <el-form-item label="订单"><el-input v-model="form.productionOrderNo" /></el-form-item>
      <el-form-item label="工序"><el-input v-model="form.opNo" /></el-form-item>
      <el-form-item label="合格"><el-input v-model="form.goodQty" /></el-form-item>
      <el-form-item label="不合格"><el-input v-model="form.badQty" /></el-form-item>
      <el-form-item label="工时"><el-input v-model="form.workHours" /></el-form-item>
      <el-form-item label="备注"><el-input v-model="form.remark" /></el-form-item>
      <el-button type="primary" @click="submit">补录报工</el-button>
    </el-form>
    <el-table :data="pager.rows" border>
      <el-table-column prop="reportNo" label="报工号" width="180" /><el-table-column prop="orderNo" label="订单" />
      <el-table-column prop="opNo" label="工序" /><el-table-column prop="goodQty" label="合格" />
      <el-table-column prop="badQty" label="不合格" /><el-table-column prop="workerCode" label="报工人" />
      <el-table-column prop="status" label="状态" />
      <el-table-column prop="auditStatus" label="审核" />
      <el-table-column prop="remark" label="备注" />
      <el-table-column label="操作" width="180">
        <template #default="{ row }">
          <el-button link @click="audit(row, 'AUDIT')">审核</el-button>
          <el-button link @click="audit(row, 'REJECT')">驳回</el-button>
          <el-button link @click="withdraw(row)">撤回</el-button>
        </template>
      </el-table-column>
    </el-table>
    <PageBar :pager="pager" @change="pager.load" />
  </div>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useServerPager } from '../pager'
const pager = useServerPager((pageNum, pageSize) => http.get(`/api/pr/work-report?orgCode=HQ&dateFrom=2026-01-01&pageNum=${pageNum}&pageSize=${pageSize}`))
const form = reactive({ productionOrderNo: '', opNo: '10', goodQty: '1', badQty: '0', workHours: '1.00', remark: '', reportMode: 'MANUAL', source: 'SUPPLEMENT' })
onMounted(() => pager.load())
async function submit() {
  try { await http.post('/api/pr/work-report', form); ElMessage.success('已报工'); await pager.load() } catch (e) { ElMessage.error(e.message) }
}
async function audit(row, action) {
  try { await http.post(`/api/pr/work-report/${row.reportNo}/audit`, { action, reason: '审核驳回' }); ElMessage.success('已处理'); await pager.load() } catch (e) { ElMessage.error(e.message) }
}
async function withdraw(row) {
  try { await http.post(`/api/pr/work-report/${row.reportNo}/withdraw`, { reason: '录错撤回' }); ElMessage.success('已撤回'); await pager.load() } catch (e) { ElMessage.error(e.message) }
}
</script>
