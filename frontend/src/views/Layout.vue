<template>
  <el-container class="shell">
    <el-aside width="220px">
      <div class="brand">综合数据中心系统</div>
      <el-menu :default-active="route.path" router background-color="#14324f" text-color="#d9e2ec" active-text-color="#ffffff">
        <el-menu-item v-for="item in menus" :key="item.path" :index="item.path">{{ item.name }}</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="top">
        <span>{{ route.meta.title }}</span>
        <div>
          <span class="who">{{ userName }}</span>
          <el-button link type="primary" @click="pwdVisible = true">修改密码</el-button>
          <el-button link @click="logout">退出</el-button>
        </div>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
    <el-dialog v-model="pwdVisible" title="修改密码" width="420px">
      <el-form label-width="90px">
        <el-form-item label="原密码"><el-input v-model="pwd.oldPassword" type="password" show-password /></el-form-item>
        <el-form-item label="新密码"><el-input v-model="pwd.newPassword" type="password" show-password placeholder="至少 8 位，含字母和数字" /></el-form-item>
        <el-form-item label="确认密码"><el-input v-model="pwd.confirm" type="password" show-password /></el-form-item>
      </el-form>
      <template #footer><el-button type="primary" @click="savePassword">保存</el-button></template>
    </el-dialog>
  </el-container>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'

const route = useRoute()
const router = useRouter()
const userName = ref(localStorage.getItem('userName') || '')
const pwdVisible = ref(false)
const pwd = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const allowed = ref(['home', 'rp', 'pu', 'sd', 'wm', 'pr', 'qc', 'bc', 'fi', 'sys'])
const all = [
  { code: 'home', name: '数据看板', path: '/home' },
  { code: 'rp', name: '经营报表', path: '/rp' },
  { code: 'pu', name: '采购管理', path: '/pu' },
  { code: 'sd', name: '销售管理', path: '/sd' },
  { code: 'wm', name: '库存管理', path: '/wm' },
  { code: 'pr', name: '生产管理', path: '/pr' },
  { code: 'qc', name: '质量管理', path: '/qc' },
  { code: 'bc', name: '报工管理', path: '/bc' },
  { code: 'fi', name: '往来管理', path: '/fi' },
  { code: 'sys', name: '系统管理', path: '/sys' }
]
const menus = computed(() => all.filter((item) => allowed.value.includes(item.code)))

onMounted(async () => {
  try {
    const me = await http.get('/api/sys/me')
    allowed.value = me.menus || []
    userName.value = me.userName || ''
    localStorage.setItem('userName', userName.value)
  } catch (error) {
    /* 菜单加载失败时保留本地登录态，接口会继续返回原因 */
  }
})

function logout() {
  localStorage.clear()
  router.push('/login')
}

async function savePassword() {
  if (pwd.newPassword !== pwd.confirm) {
    ElMessage.error('两次输入的新密码不一致')
    return
  }
  try {
    await http.post('/api/sys/password', { oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    ElMessage.success('密码已修改')
    pwdVisible.value = false
    pwd.oldPassword = ''
    pwd.newPassword = ''
    pwd.confirm = ''
  } catch (error) {
    ElMessage.error(error.message)
  }
}
</script>

<style scoped>
.shell { height: 100vh; overflow: hidden; }
.el-aside { background: #14324f; height: 100vh; overflow-y: auto; flex-shrink: 0; }
.shell > .el-container { min-height: 0; height: 100vh; overflow: hidden; }
.brand { color: #fff; font-weight: 700; padding: 18px 16px; line-height: 1.4; }
.top { background: #fff; display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid #e4e7eb; flex-shrink: 0; }
.who { margin-right: 12px; color: #52606d; }
.el-main { background: #f4f6f8; min-height: 0; overflow-y: auto; }
</style>
