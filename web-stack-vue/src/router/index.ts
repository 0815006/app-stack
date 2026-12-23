import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'

const routes: RouteRecordRaw[] = [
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

router.afterEach((to) => {
  const title = typeof to.meta.title === 'string' ? to.meta.title : ''
  document.title = title ? `${title} - 斯塔克工具` : '斯塔克工具'
})

export default router
