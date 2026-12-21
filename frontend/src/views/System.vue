<template>
  <div class="page">
    <el-tabs>
      <el-tab-pane label="用户与角色">
        <h3>添加用户</h3>
        <el-form inline>
          <el-form-item label="账号"><el-input v-model="user.account" maxlength="32" /></el-form-item>
          <el-form-item label="姓名"><el-input v-model="user.userName" /></el-form-item>
          <el-form-item label="密码"><el-input v-model="user.password" type="password" show-password placeholder="至少 8 位，含字母和数字" /></el-form-item>
          <el-form-item label="部门"><el-input v-model="user.deptCode" /></el-form-item>
          <el-form-item label="数据范围">
            <el-select v-model="user.dataScope" style="width: 120px">
              <el-option label="本人" value="SELF" /><el-option label="本部门" value="DEPT" /><el-option label="全公司" value="COMPANY" />
            </el-select>
          </el-form-item>
          <el-form-item label="角色">
            <el-select v-model="user.roles" multiple style="width: 220px">
              <el-option v-for="item in roles" :key="item.code" :label="item.name" :value="item.code" />
            </el-select>
          </el-form-item>
          <el-button type="primary" @click="saveUser">保存用户</el-button>
        </el-form>
        <el-table :data="userPager.rows" border>
          <el-table-column prop="account" label="账号" /><el-table-column prop="userName" label="姓名" />
          <el-table-column label="角色"><template #default="{ row }">{{ (row.roles || []).join('、') }}</template></el-table-column>
          <el-table-column prop="deptCode" label="部门" /><el-table-column prop="dataScope" label="数据范围" />
          <el-table-column prop="status" label="状态" />
          <el-table-column label="操作" width="140">
            <template #default="{ row }">
              <el-button link @click="editUser(row)">编辑</el-button>
              <el-button link @click="unlock(row)">解锁</el-button>
            </template>
          </el-table-column>
        </el-table>
        <PageBar :pager="userPager" />
        <h3>添加角色</h3>
        <el-form inline>
          <el-form-item label="编码"><el-input v-model="role.code" maxlength="32" /></el-form-item>
          <el-form-item label="名称"><el-input v-model="role.name" /></el-form-item>
          <el-form-item label="菜单">
            <el-select v-model="role.menus" multiple style="width: 260px">
              <el-option v-for="item in menus" :key="item.code" :label="item.name" :value="item.code" />
            </el-select>
          </el-form-item>
          <el-button type="primary" @click="saveRole">保存角色</el-button>
        </el-form>
        <el-table :data="rolePager.rows" border>
          <el-table-column prop="code" label="编码" width="140" /><el-table-column prop="name" label="名称" width="160" />
          <el-table-column label="菜单"><template #default="{ row }">{{ menuNames(row.menus) }}</template></el-table-column>
        </el-table>
        <PageBar :pager="rolePager" />
      </el-tab-pane>
      <el-tab-pane label="物料与仓库">
        <el-table :data="materialPager.rows" border>
          <el-table-column prop="code" label="编码" /><el-table-column prop="name" label="名称" />
          <el-table-column prop="spec" label="规格" /><el-table-column prop="unitCode" label="单位" />
          <el-table-column prop="batchFlag" label="批号" /><el-table-column prop="serialFlag" label="序列号" />
          <el-table-column prop="inspectFlag" label="检验" /><el-table-column prop="defaultWh" label="默认仓" />
          <el-table-column prop="safetyStock" label="安全库存" /><el-table-column prop="maxStock" label="上限" /><el-table-column prop="refPrice" label="参考价" />
        </el-table>
        <PageBar :pager="materialPager" />
        <el-table :data="warehousePager.rows" border style="margin-top: 12px">
          <el-table-column prop="code" label="仓库" /><el-table-column prop="name" label="名称" /><el-table-column prop="whType" label="类型" />
        </el-table>
        <PageBar :pager="warehousePager" />
      </el-tab-pane>
      <el-tab-pane label="参数">
        <el-table :data="paramPager.rows" border>
          <el-table-column prop="paramKey" label="参数" width="180" /><el-table-column prop="remark" label="说明" />
          <el-table-column label="值"><template #default="{ row }"><el-input v-model="row.paramValue" /></template></el-table-column>
          <el-table-column width="100"><template #default="{ row }"><el-button link @click="saveParam(row)">保存</el-button></template></el-table-column>
        </el-table>
        <PageBar :pager="paramPager" />
      </el-tab-pane>
      <el-tab-pane label="部门">
        <el-form inline>
          <el-form-item label="编码"><el-input v-model="dept.code" /></el-form-item>
          <el-form-item label="名称"><el-input v-model="dept.name" /></el-form-item>
          <el-button type="primary" @click="saveDept">保存部门</el-button>
        </el-form>
        <el-table :data="deptPager.rows" border><el-table-column prop="code" label="编码" /><el-table-column prop="name" label="名称" /></el-table>
        <PageBar :pager="deptPager" />
      </el-tab-pane>
      <el-tab-pane label="数据字典">
        <el-form inline>
          <el-form-item label="类型"><el-input v-model="dict.dictType" /></el-form-item>
          <el-form-item label="编码"><el-input v-model="dict.code" /></el-form-item>
          <el-form-item label="名称"><el-input v-model="dict.name" /></el-form-item>
          <el-button type="primary" @click="saveDict">保存字典</el-button>
        </el-form>
        <el-table :data="dictPager.rows" border>
          <el-table-column prop="dictType" label="类型" /><el-table-column prop="code" label="编码" /><el-table-column prop="name" label="名称" />
        </el-table>
        <PageBar :pager="dictPager" />
      </el-tab-pane>
      <el-tab-pane label="审批流程">
        <el-table :data="flowPager.rows" border>
          <el-table-column prop="billType" label="单据" width="90" />
          <el-table-column prop="nodeNo" label="节点" width="70" />
          <el-table-column label="名称"><template #default="{ row }"><el-input v-model="row.nodeName" /></template></el-table-column>
          <el-table-column label="角色"><template #default="{ row }"><el-input v-model="row.roleCode" /></template></el-table-column>
          <el-table-column width="90"><template #default="{ row }"><el-button link @click="saveFlow(row)">保存</el-button></template></el-table-column>
        </el-table>
        <PageBar :pager="flowPager" />
      </el-tab-pane>
      <el-tab-pane label="登录日志">
        <el-table :data="loginPager.rows" border>
          <el-table-column prop="createdAt" label="时间" width="180" /><el-table-column prop="account" label="账号" />
          <el-table-column prop="success" label="成功" width="70" /><el-table-column prop="ip" label="IP" />
          <el-table-column prop="device" label="设备" /><el-table-column prop="message" label="说明" />
        </el-table>
        <PageBar :pager="loginPager" />
      </el-tab-pane>
      <el-tab-pane label="备份与培训">
        <el-button type="primary" @click="backup">导出数据备份</el-button>
        <p v-if="backupFile">备份文件：<a :href="backupFile" target="_blank">{{ backupFile }}</a></p>
        <h3>操作说明</h3>
        <p>采购：申请审核后生成订单，到货后检验并入库。销售：报价审核后转订单，出库后形成应收。生产：按工艺路线报工，上道工序未完成时不能报下道。库存低于安全库存、应收超期和质检不合格会写入消息。</p>
      </el-tab-pane>
      <el-tab-pane label="操作日志">
        <el-table :data="logPager.rows" border>
          <el-table-column prop="createdAt" label="时间" width="180" /><el-table-column prop="userAccount" label="操作人" />
          <el-table-column prop="moduleName" label="模块" /><el-table-column prop="actionName" label="动作" />
          <el-table-column prop="objectKey" label="对象" /><el-table-column prop="afterText" label="内容" />
        </el-table>
        <PageBar :pager="logPager" @change="logPager.load" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import PageBar from '../components/PageBar.vue'
import { useLocalPager, useServerPager } from '../pager'
const users = ref([]); const roles = ref([]); const menus = ref([]); const materials = ref([]); const warehouses = ref([]); const params = ref([])
const depts = ref([]); const dicts = ref([]); const flows = ref([]); const loginLogs = ref([]); const backupFile = ref('')
const userPager = useLocalPager(users)
const rolePager = useLocalPager(roles)
const materialPager = useLocalPager(materials)
const warehousePager = useLocalPager(warehouses)
const paramPager = useLocalPager(params)
const deptPager = useLocalPager(depts)
const dictPager = useLocalPager(dicts)
const flowPager = useLocalPager(flows)
const loginPager = useLocalPager(loginLogs)
const logPager = useServerPager((pageNum, pageSize) => http.get(`/api/sys/logs?orgCode=HQ&dateFrom=2026-01-01&pageNum=${pageNum}&pageSize=${pageSize}`))
const dept = reactive({ code: '', name: '' })
const dict = reactive({ dictType: 'MAT_CAT', code: '', name: '' })
const user = reactive({ account: '', userName: '', password: '', deptCode: '', dataScope: 'DEPT', roles: [] })
const role = reactive({ code: '', name: '', menus: ['home'] })
onMounted(async () => {
  await loadUsers()
  materials.value = await http.get('/api/md/materials?orgCode=HQ')
  warehouses.value = await http.get('/api/md/warehouses?orgCode=HQ')
  params.value = await http.get('/api/sys/params')
  await logPager.load()
  depts.value = await http.get('/api/sys/depts')
  dicts.value = await http.get('/api/sys/dicts')
  flows.value = await http.get('/api/sys/flows')
  loginLogs.value = await http.get('/api/sys/login-logs')
})
async function loadUsers() {
  users.value = await http.get('/api/sys/users?orgCode=HQ')
  roles.value = await http.get('/api/sys/roles')
  menus.value = await http.get('/api/sys/menus')
}
function menuNames(codes) {
  return (codes || []).map((code) => menus.value.find((item) => item.code === code)?.name || code).join('、')
}
function editUser(row) {
  user.account = row.account
  user.userName = row.userName
  user.password = ''
  user.deptCode = row.deptCode || ''
  user.dataScope = row.dataScope
  user.roles = [...(row.roles || [])]
}
async function saveUser() {
  try {
    await http.post('/api/sys/users', { ...user, password: user.password || undefined })
    ElMessage.success('用户已保存')
    user.account = ''
    user.userName = ''
    user.password = ''
    user.roles = []
    await loadUsers()
  } catch (error) { ElMessage.error(error.message) }
}
async function saveRole() {
  try {
    await http.post('/api/sys/roles', role)
    ElMessage.success('角色已保存')
    role.code = ''
    role.name = ''
    role.menus = ['home']
    await loadUsers()
  } catch (error) { ElMessage.error(error.message) }
}
async function saveDept() { await http.post('/api/sys/depts', dept); depts.value = await http.get('/api/sys/depts'); ElMessage.success('已保存') }
async function saveDict() { await http.post('/api/sys/dicts', dict); dicts.value = await http.get('/api/sys/dicts'); ElMessage.success('已保存') }
async function saveFlow(row) { await http.put('/api/sys/flows', row); ElMessage.success('已保存') }
async function backup() { const data = await http.post('/api/sys/backup'); backupFile.value = data.file; ElMessage.success('备份完成') }
async function unlock(row) { await http.post(`/api/sys/users/${row.account}/unlock`); ElMessage.success('已解锁') }
async function saveParam(row) { await http.put('/api/sys/params', { paramKey: row.paramKey, paramValue: row.paramValue }); ElMessage.success('已保存') }
</script>
