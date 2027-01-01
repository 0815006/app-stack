import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录' },
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/views/Register.vue'),
    meta: { title: '注册' },
  },
  {
    path: '/',
    component: () => import('@/components/Layout/index.vue'),
    redirect: '/home',
    children: [
      {
        path: 'home',
        name: 'Home',
        component: () => import('@/views/Home.vue'),
        meta: { title: '首页' },
      },
      {
        path: 'format-xml',
        name: 'FormatXml',
        component: () => import('@/views/FormatXml.vue'),
        meta: { title: '格式化 XML' },
      },
      {
        path: 'format-html',
        name: 'FormatHtml',
        component: () => import('@/views/FormatHtml.vue'),
        meta: { title: '格式化 HTML' },
      },
      {
        path: 'format-sql',
        name: 'FormatSql',
        component: () => import('@/views/FormatSql.vue'),
        meta: { title: '格式化 SQL' },
      },
      {
        path: 'format-json',
        name: 'FormatJson',
        component: () => import('@/views/FormatJson.vue'),
        meta: { title: '格式化 JSON' },
      },
      {
        path: 'format-yaml',
        name: 'FormatYaml',
        component: () => import('@/views/FormatYaml.vue'),
        meta: { title: '格式化 YAML' },
      },
      {
        path: 'format-css',
        name: 'FormatCss',
        component: () => import('@/views/FormatCss.vue'),
        meta: { title: '格式化 CSS' },
      },
      {
        path: 'format-markdown',
        name: 'FormatMarkdown',
        component: () => import('@/views/FormatMarkdown.vue'),
        meta: { title: '格式化 Markdown' },
      },
      {
        path: 'format-csv',
        name: 'FormatCsv',
        component: () => import('@/views/FormatCsv.vue'),
        meta: { title: '格式化 CSV' },
      },
      {
        path: 'encode-decode',
        name: 'EncodeDecode',
        component: () => import('@/views/EncodeDecode.vue'),
        meta: { title: '编码解码' },
      },
      {
        path: 'number-base',
        name: 'NumberBase',
        component: () => import('@/views/NumberBase.vue'),
        meta: { title: '进制转换' },
      },
      {
        path: 'encrypt-tool',
        name: 'EncryptTool',
        component: () => import('@/views/EncryptTool.vue'),
        meta: { title: '加密解密' },
      },
      {
        path: 'text-comparison',
        name: 'TextComparison',
        component: () => import('@/views/TextComparison.vue'),
        meta: { title: '文本比对' },
      },
      {
        path: 'json-to-excel',
        name: 'JsonToExcel',
        component: () => import('@/views/JsonToExcel.vue'),
        meta: { title: 'JSON 转 Excel' },
      },
      {
        path: 'excel-to-sql',
        name: 'ExcelToSql',
        component: () => import('@/views/ExcelToSql.vue'),
        meta: { title: 'Excel 转 SQL' },
      },
      {
        path: 'excel-to-json',
        name: 'ExcelToJson',
        component: () => import('@/views/ExcelToJson.vue'),
        meta: { title: 'Excel 转 JSON' },
      },
      {
        path: 'json-to-sql',
        name: 'JsonToSql',
        component: () => import('@/views/JsonToSql.vue'),
        meta: { title: 'JSON 转 SQL' },
      },
      {
        path: 'text-extract',
        name: 'TextExtract',
        component: () => import('@/views/TextExtract.vue'),
        meta: { title: '文本提取', requiresAuth: true },
      },
      {
        path: 'config-converter',
        name: 'ConfigConverter',
        component: () => import('@/views/ConfigConverter.vue'),
        meta: { title: '配置转换' },
      },
      {
        path: 'xmind',
        name: 'Xmind',
        component: () => import('@/views/Xmind.vue'),
        meta: { title: '思维导图', requiresAuth: true },
      },
      {
        path: 'db-tools/backup',
        name: 'DbBackup',
        component: () => import('@/views/DbBackup.vue'),
        meta: { title: '数据库备份恢复', requiresAuth: true },
      },
      {
        path: 'db-tools/migrate',
        name: 'DataMigration',
        component: () => import('@/views/DataMigration.vue'),
        meta: { title: '数据库迁移比对', requiresAuth: true },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/NotFound.vue'),
    meta: { title: '页面未找到' },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach(async (to) => {
  const authStore = useAuthStore()
  if (authStore.status === 'unknown') {
    await authStore.initialize()
  }
  if (to.meta.requiresAuth && authStore.status !== 'authenticated') {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if ((to.name === 'Login' || to.name === 'Register') && authStore.status === 'authenticated') {
    const redirect = typeof to.query.redirect === 'string'
      && to.query.redirect.startsWith('/') && !to.query.redirect.startsWith('//')
      ? to.query.redirect : '/home'
    return redirect
  }
  return true
})

router.afterEach((to) => {
  const title = typeof to.meta.title === 'string' ? to.meta.title : ''
  document.title = title ? `${title} - 斯塔克工具` : '斯塔克工具'
})

export default router
