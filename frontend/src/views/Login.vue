<template>
  <div class="login">
    <div class="card">
      <h1>综合指标数据中心系统</h1>
      <p>业务过程数据的统一入口。请使用分配的账号登录。</p>
      <el-form :model="form" label-position="top" @submit.prevent="submit">
        <el-form-item label="账号">
          <el-input v-model="form.account" maxlength="32" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password maxlength="64" />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading" style="width: 100%">登录</el-button>
      </el-form>
      <el-collapse class="accounts">
        <el-collapse-item title="演示账号（密码均为 Init@2026）" name="1">
          <p>admin 系统管理员，buyer 采购，seller 销售，keeper 仓管，whlead 仓管主管</p>
          <p>planner 生产，qc01 质检，worker 操作工，leader 班组长，acct 往来会计，boss 管理层</p>
        </el-collapse-item>
      </el-collapse>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'

const router = useRouter()
const loading = ref(false)
const form = reactive({ account: 'admin', password: 'Init@2026' })

async function submit() {
  loading.value = true
  try {
    const data = await http.post('/api/sys/auth/login', { ...form, client: 'PC' })
    localStorage.setItem('token', data.token)
    localStorage.setItem('userName', data.userName)
    localStorage.setItem('roles', JSON.stringify(data.roles))
    router.push('/home')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login { min-height: 100vh; display: grid; place-items: center; background: #e8eef3; }
.card { width: 420px; background: #fff; padding: 32px; border-radius: 8px; box-shadow: 0 8px 24px rgba(20, 40, 60, 0.08); }
h1 { margin: 0 0 8px; font-size: 24px; color: #14324f; }
p { color: #52606d; }
.accounts { margin-top: 16px; }
</style>
