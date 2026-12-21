<template>
  <div class="page">
    <el-tabs>
      <el-tab-pane label="用户与角色">
        <el-table :data="users" border>
          <el-table-column prop="account" label="账号" /><el-table-column prop="userName" label="姓名" />
          <el-table-column prop="deptCode" label="部门" /><el-table-column prop="dataScope" label="数据范围" />
          <el-table-column prop="status" label="状态" />
          <el-table-column label="操作" width="100"><template #default="{ row }"><el-button link @click="unlock(row)">解锁</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="物料与仓库">
        <el-table :data="materials" border>
          <el-table-column prop="code" label="编码" /><el-table-column prop="name" label="名称" />
          <el-table-column prop="spec" label="规格" /><el-table-column prop="unitCode" label="单位" />
          <el-table-column prop="batchFlag" label="批号" /><el-table-column prop="serialFlag" label="序列号" />
          <el-table-column prop="inspectFlag" label="检验" /><el-table-column prop="defaultWh" label="默认仓" />
        </el-table>
        <el-table :data="warehouses" border style="margin-top: 12px">
          <el-table-column prop="code" label="仓库" /><el-table-column prop="name" label="名称" /><el-table-column prop="whType" label="类型" />
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="参数">
        <el-table :data="params" border>
          <el-table-column prop="paramKey" label="参数" width="180" /><el-table-column prop="remark" label="说明" />
          <el-table-column label="值"><template #default="{ row }"><el-input v-model="row.paramValue" /></template></el-table-column>
          <el-table-column width="100"><template #default="{ row }"><el-button link @click="saveParam(row)">保存</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="操作日志">
        <el-table :data="logs" border>
          <el-table-column prop="createdAt" label="时间" width="180" /><el-table-column prop="userAccount" label="操作人" />
          <el-table-column prop="moduleName" label="模块" /><el-table-column prop="actionName" label="动作" />
          <el-table-column prop="objectKey" label="对象" /><el-table-column prop="afterText" label="内容" />
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
const users = ref([]); const materials = ref([]); const warehouses = ref([]); const params = ref([]); const logs = ref([])
onMounted(async () => {
  users.value = await http.get('/api/sys/users?orgCode=HQ')
  materials.value = await http.get('/api/md/materials?orgCode=HQ')
  warehouses.value = await http.get('/api/md/warehouses?orgCode=HQ')
  params.value = await http.get('/api/sys/params')
  logs.value = (await http.get('/api/sys/logs?orgCode=HQ&dateFrom=2026-01-01')).list
})
async function unlock(row) { await http.post(`/api/sys/users/${row.account}/unlock`); ElMessage.success('已解锁') }
async function saveParam(row) { await http.put('/api/sys/params', { paramKey: row.paramKey, paramValue: row.paramValue }); ElMessage.success('已保存') }
</script>
