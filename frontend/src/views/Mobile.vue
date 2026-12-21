<template>
  <div class="mobile">
    <h1>扫码报工</h1>
    <p>综合数据中心系统</p>
    <el-input v-model="account" placeholder="账号" />
    <el-input v-model="password" type="password" placeholder="密码" style="margin-top: 8px" />
    <el-button type="primary" style="width: 100%; margin-top: 8px" @click="login">登录</el-button>
    <el-button style="width: 100%; margin-top: 8px" @click="pwdVisible = true">修改密码</el-button>
    <el-input v-model="code" placeholder="扫描或粘贴工序码" style="margin-top: 16px" />
    <el-button style="width: 100%; margin-top: 8px" @click="scan">解析码值</el-button>
    <el-card v-if="biz" style="margin-top: 12px">
      <div>订单 {{ biz.productionOrderNo }}</div>
      <div>工序 {{ biz.opNo }}</div>
    </el-card>
    <el-form label-position="top" style="margin-top: 12px">
      <el-form-item label="合格数量"><el-input v-model="goodQty" /></el-form-item>
      <el-form-item label="不合格数量"><el-input v-model="badQty" /></el-form-item>
      <el-form-item label="工时"><el-input v-model="hours" /></el-form-item>
      <el-button type="primary" style="width: 100%" @click="report">提交报工</el-button>
    </el-form>
    <el-table :data="pager.rows" size="small" style="margin-top: 12px">
      <el-table-column prop="reportNo" label="单号" /><el-table-column prop="goodQty" label="合格" width="70" />
    </el-table>
    <PageBar :pager="pager" @change="pager.load" />
    <el-dialog v-model="pwdVisible" title="修改密码" width="90%">
      <el-input v-model="pwd.oldPassword" type="password" show-password placeholder="原密码" />
      <el-input v-model="pwd.newPassword" type="password" show-password placeholder="新密码，至少 8 位，含字母和数字" style="margin-top: 8px" />
      <el-input v-model="pwd.confirm" type="password" show-password placeholder="确认新密码" style="margin-top: 8px" />
      <el-button type="primary" style="width: 100%; margin-top: 12px" @click="savePassword">保存</el-button>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useServerPager } from '../pager'
const account = ref('worker'); const password = ref('Init@2026'); const code = ref(''); const biz = ref(null)
const goodQty = ref('1'); const badQty = ref('0'); const hours = ref('0.50')
const pager = useServerPager((pageNum, pageSize) => http.get(`/api/pr/work-report?orgCode=HQ&dateFrom=2026-01-01&pageNum=${pageNum}&pageSize=${pageSize}`))
const pwdVisible = ref(false)
const pwd = reactive({ oldPassword: '', newPassword: '', confirm: '' })
async function login() {
  try {
    const data = await http.post('/api/sys/auth/login', { account: account.value, password: password.value, client: 'MOBILE' })
    localStorage.setItem('token', data.token)
    ElMessage.success('已登录 ' + data.userName)
    await pager.load()
  } catch (e) { ElMessage.error(e.message) }
}
async function savePassword() {
  if (!localStorage.getItem('token')) { ElMessage.error('请先登录'); return }
  if (pwd.newPassword !== pwd.confirm) { ElMessage.error('两次输入的新密码不一致'); return }
  try {
    await http.post('/api/sys/password', { oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    ElMessage.success('密码已修改')
    pwdVisible.value = false
    pwd.oldPassword = ''
    pwd.newPassword = ''
    pwd.confirm = ''
  } catch (e) { ElMessage.error(e.message) }
}
async function scan() {
  try {
    const data = await http.post('/api/bc/scan', { codeValue: code.value, scene: 'PROCESS' })
    biz.value = data.bizObject
  } catch (e) { ElMessage.error(e.message) }
}
async function report() {
  if (!biz.value) { ElMessage.error('请先解析工序码'); return }
  try {
    const data = await http.post('/api/pr/work-report', {
      productionOrderNo: biz.value.productionOrderNo, opNo: biz.value.opNo, goodQty: goodQty.value, badQty: badQty.value,
      workHours: hours.value, reportMode: 'SCAN', source: 'SITE'
    })
    ElMessage.success('累计合格 ' + data.accumulatedGoodQty)
    await pager.load()
  } catch (e) { ElMessage.error(e.message) }
}
</script>

<style scoped>
.mobile { max-width: 420px; margin: 0 auto; padding: 16px; background: #fff; min-height: 100vh; }
h1 { margin: 0; color: #14324f; }
</style>
