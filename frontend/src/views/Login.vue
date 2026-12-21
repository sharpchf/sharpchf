<template>
  <div class="login">
    <div class="card">
      <div class="logo">零诺</div>
      <p class="company">杭州零诺数据有限公司</p>
      <h1>综合数据中心系统</h1>
      <p>采购、销售、库存、生产、质量与往来业务的统一入口。</p>
      <el-form :model="form" label-position="top" @submit.prevent="submit">
        <el-form-item label="账号"><el-input v-model="form.account" maxlength="32" /></el-form-item>
        <el-form-item label="密码"><el-input v-model="form.password" type="password" show-password maxlength="64" /></el-form-item>
        <el-form-item label="验证码">
          <div class="captcha">
            <el-input v-model="form.captcha" maxlength="8" />
            <img v-if="captchaImage" :src="captchaImage" alt="验证码" @click="loadCaptcha" />
          </div>
        </el-form-item>
        <el-checkbox v-model="remember">记住账号</el-checkbox>
        <el-button type="primary" native-type="submit" :loading="loading" style="width: 100%; margin-top: 8px">登录</el-button>
      </el-form>
      <el-button link type="primary" @click="forgotVisible = true">忘记密码</el-button>
      <el-collapse class="accounts">
        <el-collapse-item title="演示账号（密码均为 Init@2026）" name="1">
          <p>admin 系统管理员，buyer 采购，seller 销售，keeper 仓管，whlead 仓管主管</p>
          <p>planner 生产，qc01 质检，worker 操作工，leader 班组长，acct 往来会计，boss 管理层</p>
        </el-collapse-item>
      </el-collapse>
    </div>
    <el-dialog v-model="forgotVisible" title="重置密码" width="420px">
      <el-form label-width="80px">
        <el-form-item label="账号"><el-input v-model="reset.account" /></el-form-item>
        <el-form-item label="验证码">
          <div class="captcha"><el-input v-model="reset.captcha" /><img v-if="captchaImage" :src="captchaImage" alt="验证码" @click="loadCaptcha" /></div>
        </el-form-item>
        <el-form-item label="重置码"><el-input v-model="reset.resetCode" placeholder="向管理员索取" /></el-form-item>
        <el-form-item label="新密码"><el-input v-model="reset.password" type="password" show-password /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="askReset">申请重置码</el-button>
        <el-button type="primary" @click="doReset">设置新密码</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'

const router = useRouter()
const loading = ref(false)
const remember = ref(true)
const forgotVisible = ref(false)
const captchaImage = ref('')
const form = reactive({ account: localStorage.getItem('rememberAccount') || 'admin', password: 'Init@2026', captcha: '', captchaId: '', requireCaptcha: true })
const reset = reactive({ account: '', captcha: '', captchaId: '', resetCode: '', password: '', requireCaptcha: true })

onMounted(loadCaptcha)
async function loadCaptcha() {
  const data = await http.get('/api/sys/auth/captcha')
  form.captchaId = data.captchaId
  reset.captchaId = data.captchaId
  captchaImage.value = data.image
}
async function submit() {
  loading.value = true
  try {
    const data = await http.post('/api/sys/auth/login', { ...form })
    localStorage.setItem('token', data.token)
    localStorage.setItem('userName', data.userName)
    localStorage.setItem('roles', JSON.stringify(data.roles))
    if (remember.value) localStorage.setItem('rememberAccount', form.account)
    else localStorage.removeItem('rememberAccount')
    router.push('/home')
  } catch (error) {
    ElMessage.error(error.message)
    await loadCaptcha()
  } finally {
    loading.value = false
  }
}
async function askReset() {
  try {
    const data = await http.post('/api/sys/auth/forgot', { account: reset.account, captcha: reset.captcha, captchaId: reset.captchaId, requireCaptcha: true })
    ElMessage.success(data.message)
    await loadCaptcha()
  } catch (error) {
    ElMessage.error(error.message)
    await loadCaptcha()
  }
}
async function doReset() {
  try {
    await http.post('/api/sys/auth/reset', reset)
    ElMessage.success('密码已更新，请重新登录')
    forgotVisible.value = false
  } catch (error) {
    ElMessage.error(error.message)
  }
}
</script>

<style scoped>
.login { min-height: 100vh; display: grid; place-items: center; background: #e8eef3; }
.card { width: 420px; background: #fff; padding: 32px; border-radius: 8px; box-shadow: 0 8px 24px rgba(20, 40, 60, 0.08); }
.logo { width: 48px; height: 48px; border-radius: 8px; background: #14324f; color: #fff; display: grid; place-items: center; font-weight: 700; }
.company { margin: 10px 0 0; color: #14324f; font-weight: 600; }
h1 { margin: 4px 0 8px; font-size: 24px; color: #14324f; }
p { color: #52606d; }
.accounts { margin-top: 16px; }
.captcha { display: flex; gap: 8px; width: 100%; }
.captcha img { height: 32px; cursor: pointer; border: 1px solid #d9e2ec; }
</style>
