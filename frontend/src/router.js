import { createRouter, createWebHashHistory } from 'vue-router'
import Login from './views/Login.vue'
import Layout from './views/Layout.vue'
import Home from './views/Home.vue'
import Purchase from './views/Purchase.vue'
import Sales from './views/Sales.vue'
import Stock from './views/Stock.vue'
import Production from './views/Production.vue'
import Quality from './views/Quality.vue'
import Work from './views/Work.vue'
import Mobile from './views/Mobile.vue'
import Finance from './views/Finance.vue'
import System from './views/System.vue'
import Reports from './views/Reports.vue'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', component: Login },
    { path: '/m', component: Mobile },
    {
      path: '/',
      component: Layout,
      redirect: '/home',
      children: [
        { path: 'home', component: Home, meta: { title: '数据看板' } },
        { path: 'rp', component: Reports, meta: { title: '经营报表' } },
        { path: 'pu', component: Purchase, meta: { title: '采购管理' } },
        { path: 'sd', component: Sales, meta: { title: '销售管理' } },
        { path: 'wm', component: Stock, meta: { title: '库存管理' } },
        { path: 'pr', component: Production, meta: { title: '生产管理' } },
        { path: 'qc', component: Quality, meta: { title: '质量管理' } },
        { path: 'bc', component: Work, meta: { title: '报工管理' } },
        { path: 'fi', component: Finance, meta: { title: '往来管理' } },
        { path: 'sys', component: System, meta: { title: '系统管理' } }
      ]
    }
  ]
})

router.beforeEach((to) => {
  const token = localStorage.getItem('token')
  const open = to.path === '/login' || to.path === '/m'
  if (!open && !token) return '/login'
  if (to.path === '/login' && token) return '/home'
})

export default router
