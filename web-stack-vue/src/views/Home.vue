<template>
  <div class="home-page">
    <header class="home-hero">
      <div>
        <span class="eyebrow">STACK WORKSPACE</span>
        <h1>斯塔克工具工作台</h1>
        <p>{{ toolCount }} 个日常工具：格式化、数据转换、文本与导图、编码与进制、加密解密和数据库维护。</p>
      </div>
      <div class="status-card" aria-live="polite">
        <div class="status-header">
          <div class="status-line">
            <span class="status-dot" :class="`is-${healthState}`" aria-hidden="true"></span>
            <span class="status-value">{{ statusTitle }}</span>
          </div>
          <el-button
            class="status-refresh"
            link
            type="primary"
            size="small"
            :loading="healthState === 'checking'"
            :disabled="healthState === 'checking'"
            @click="checkHealth"
          >
            <el-icon v-if="healthState !== 'checking'" aria-hidden="true"><Refresh /></el-icon>
            重新检查
          </el-button>
        </div>
        <p v-if="healthState !== 'online'" class="status-message">{{ healthMessage }}</p>
        <span v-if="lastChecked && healthState !== 'checking'" class="checked-time">{{ lastChecked }}</span>
      </div>
    </header>

    <section class="quick-section" aria-labelledby="quick-title">
      <div class="section-heading">
        <h2 id="quick-title">常用工具</h2>
      </div>
      <div class="quick-grid">
        <router-link
          v-for="item in quickTools"
          :key="item.path"
          class="quick-card"
          :to="item.path"
        >
          <el-icon class="quick-icon" aria-hidden="true"><component :is="item.icon" /></el-icon>
          <span class="quick-name">{{ item.title }}</span>
          <span class="quick-desc">{{ item.description }}</span>
          <el-icon v-if="item.requiresAuth" class="quick-lock" aria-hidden="true"><Lock /></el-icon>
          <span v-if="item.requiresAuth" class="sr-only">，需登录后使用</span>
        </router-link>
      </div>
    </section>

    <section class="all-section" aria-labelledby="all-title">
      <div class="section-heading">
        <h2 id="all-title">全部工具</h2>
      </div>
      <div class="group-grid">
        <article
          v-for="group in toolGroups"
          :key="group.title"
          class="group-card"
          :class="{ 'group-card--two-column': group.columns === 2 }"
        >
          <header class="group-header">
            <el-icon aria-hidden="true"><component :is="group.icon" /></el-icon>
            <h3>{{ group.title }}</h3>
          </header>
          <ul v-if="!group.triangle" class="group-list">
            <li v-for="item in group.items" :key="item.path">
              <router-link :to="item.path" class="group-link">
                {{ item.title }}
                <el-icon v-if="item.requiresAuth" class="group-lock" aria-hidden="true"><Lock /></el-icon>
                <span v-if="item.requiresAuth" class="sr-only">，需登录后使用</span>
              </router-link>
            </li>
          </ul>
          <div v-else class="triangle-box" role="group" :aria-label="`${group.title}转换入口`">
            <svg class="triangle-lines" viewBox="0 0 236 194" aria-hidden="true" focusable="false">
              <defs>
                <marker id="triangle-arrow" viewBox="0 0 6 6" refX="5" refY="3" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
                  <path d="M0 0 L6 3 L0 6 Z" />
                </marker>
                <marker id="triangle-arrow-active" viewBox="0 0 6 6" refX="5" refY="3" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
                  <path d="M0 0 L6 3 L0 6 Z" />
                </marker>
              </defs>
              <path
                class="triangle-edge triangle-edge--end"
                :class="edgeState('excel-to-json')"
                d="M38 143 C25 108 42 58 86 40"
              />
              <path
                class="triangle-edge triangle-edge--end"
                :class="edgeState('json-to-excel')"
                d="M114 40 C118 78 107 119 46 149"
              />
              <path
                class="triangle-edge triangle-edge--end"
                :class="edgeState('json-sql')"
                d="M126 37 L195 146"
              />
              <path
                class="triangle-edge triangle-edge--end"
                :class="edgeState('excel-sql')"
                d="M56 166 L185 166"
              />
            </svg>
            <span class="vertex vertex-json">JSON</span>
            <span class="vertex vertex-excel">Excel</span>
            <span class="vertex vertex-sql">SQL</span>

            <el-tooltip
              v-for="edge in triangleEdges"
              :key="edge.path"
              :content="edge.title"
              placement="top"
              :show-after="120"
            >
              <router-link
                class="edge-entry"
                :class="[edge.position, edgeState(edge.group)]"
                :to="edge.path"
                :aria-label="edge.title"
                @mouseenter="activeEdge = edge.group"
                @mouseleave="activeEdge = null"
                @focus="activeEdge = edge.group"
                @blur="activeEdge = null"
              >
                <el-icon aria-hidden="true"><component :is="edge.icon" /></el-icon>
                <span class="edge-direction" aria-hidden="true">
                  <el-icon><Right /></el-icon>
                </span>
              </router-link>
            </el-tooltip>
          </div>
        </article>
      </div>
    </section>

    <div class="home-about-entry">
      <el-button link @click="aboutOpen = true">关于</el-button>
    </div>
    <AboutDialog v-model="aboutOpen" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { Component } from 'vue'
import { useAuthStore } from '@/stores/auth'
import router from '@/router'
import AboutDialog from '@/components/common/AboutDialog.vue'
import {
  Coin,
  Document,
  DocumentCopy,
  Files,
  Grid,
  Key,
  Lock,
  MagicStick,
  Refresh,
  Right,
  Switch,
} from '@element-plus/icons-vue'
import { getHealth } from '@/api/health'

interface ToolItem {
  path: string
  title: string
  description?: string
  requiresAuth: boolean
}

const authStore = useAuthStore()
const aboutOpen = ref(false)

const quickTools: Array<ToolItem & { icon: Component; description: string }> = [
  {
    path: '/xmind',
    title: '思维导图',
    description: '思维导图编辑与导出',
    icon: Document,
    requiresAuth: true,
  },
  {
    path: '/excel-to-sql',
    title: 'Excel 转 SQL',
    description: '映射字段并生成 INSERT 语句',
    icon: Files,
    requiresAuth: false,
  },
  {
    path: '/db-tools/migrate',
    title: '数据库迁移比对',
    description: '跨库迁移与结构比对',
    icon: Switch,
    requiresAuth: true,
  },
  {
    path: '/db-tools/backup',
    title: '数据库备份恢复',
    description: '数据库备份与恢复',
    icon: Coin,
    requiresAuth: true,
  },
  {
    path: '/encrypt-tool',
    title: '加密解密',
    description: '对称、非对称与国密算法',
    icon: Key,
    requiresAuth: false,
  },
]

interface ToolGroup {
  title: string
  icon: Component
  items: ToolItem[]
  columns?: 2
  triangle?: boolean
}

const toolGroups: ToolGroup[] = [
  {
    title: '格式化工具',
    icon: MagicStick,
    items: collectGroup(['format-html', 'format-css', 'format-json', 'format-yaml', 'format-xml', 'format-sql', 'format-markdown', 'format-csv']),
    columns: 2,
  },
  {
    title: '数据转换',
    icon: Switch,
    items: collectGroup(['json-to-excel', 'excel-to-sql', 'excel-to-json', 'json-to-sql']),
    triangle: true,
  },
  {
    title: '文本与导图',
    icon: DocumentCopy,
    items: collectGroup(['text-comparison', 'text-extract', 'config-converter', 'xmind']),
  },
  {
    title: '编码与进制',
    icon: Refresh,
    items: collectGroup(['encode-decode', 'number-base']),
  },
  {
    title: '加密解密',
    icon: Key,
    items: collectGroup(['encrypt-tool']),
  },
  {
    title: '数据库工具',
    icon: Coin,
    items: collectGroup(['db-tools/backup', 'db-tools/migrate']),
  },
]

function collectGroup(paths: string[]): ToolItem[] {
  return paths
    .map((path) => {
      const resolved = router.resolve(path)
      if (resolved.name === 'NotFound') {
        return null
      }
      const title = typeof resolved.meta.title === 'string' ? resolved.meta.title : path
      return {
        path,
        title,
        requiresAuth: resolved.meta.requiresAuth === true,
      }
    })
    .filter((item): item is ToolItem => item !== null)
}

const toolCount = computed(() => toolGroups.reduce((total, group) => total + group.items.length, 0))

// 数据转换三角图：三个顶点为 JSON / Excel / SQL，边上放置转换入口图标
interface TriangleEdge {
  path: string
  title: string
  icon: Component
  group: 'json-to-excel' | 'excel-to-json' | 'json-sql' | 'excel-sql'
  position: 'edge-je-a' | 'edge-je-b' | 'edge-es-a' | 'edge-js-a'
}

type TriangleEdgeGroup = TriangleEdge['group']

const activeEdge = ref<TriangleEdgeGroup | null>(null)

function edgeState(group: TriangleEdgeGroup) {
  return {
    'is-active': activeEdge.value === group,
    'is-dimmed': activeEdge.value !== null && activeEdge.value !== group,
  }
}

const triangleEdges: TriangleEdge[] = [
  { path: '/json-to-excel', title: 'JSON 转 Excel：JSON → Excel', icon: Grid, group: 'json-to-excel', position: 'edge-je-a' },
  { path: '/excel-to-json', title: 'Excel 转 JSON：Excel → JSON', icon: Document, group: 'excel-to-json', position: 'edge-je-b' },
  { path: '/json-to-sql', title: 'JSON 转 SQL：JSON → SQL', icon: Coin, group: 'json-sql', position: 'edge-js-a' },
  { path: '/excel-to-sql', title: 'Excel 转 SQL：Excel → SQL', icon: Coin, group: 'excel-sql', position: 'edge-es-a' },
]

type HealthState = 'checking' | 'online' | 'offline'

const healthState = ref<HealthState>('checking')
const healthMessage = ref('正在连接后端服务…')
const lastChecked = ref('')

const statusTitle = computed(() => {
  if (healthState.value === 'online') return '后端服务正常'
  if (healthState.value === 'offline') return '后端服务异常'
  return '正在检查后端服务'
})

function formatCheckTime(): string {
  return new Date().toLocaleTimeString('zh-CN', {
    hour12: false,
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  })
}

async function checkHealth() {
  healthState.value = 'checking'
  healthMessage.value = '正在连接后端服务…'

  try {
    healthMessage.value = await getHealth()
    healthState.value = 'online'
  } catch {
    healthMessage.value = '无法连接后端服务，请确认服务已在 8099 端口启动。'
    healthState.value = 'offline'
  } finally {
    lastChecked.value = `最近检查 ${formatCheckTime()}`
  }
}

onMounted(() => {
  void checkHealth()
  void authStore.initialize()
})
</script>

<style scoped>
.home-page {
  width: min(1180px, 100%);
  margin: 0 auto;
}

.home-hero {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(300px, 0.8fr);
  gap: clamp(20px, 3vw, 40px);
  align-items: start;
  padding: clamp(24px, 4vw, 44px) 0 26px;
}

.eyebrow {
  display: inline-block;
  margin-bottom: 10px;
  color: var(--color-accent);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.16em;
}

h1 {
  margin-bottom: 12px;
  color: var(--color-primary);
  font-size: clamp(26px, 3.4vw, 36px);
  line-height: 1.15;
  letter-spacing: -0.03em;
}

.home-hero p {
  max-width: 640px;
  margin: 0;
  color: var(--color-muted-foreground);
  font-size: 15px;
  line-height: 1.75;
}

.status-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 16px 18px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 14px;
  box-shadow: 0 10px 26px rgba(15, 23, 42, 0.06);
}

.status-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.status-line {
  display: flex;
  align-items: center;
  gap: 10px;
}

.status-refresh {
  flex: 0 0 auto;
}

.status-dot {
  width: 10px;
  height: 10px;
  flex: 0 0 auto;
  border-radius: 50%;
  box-shadow: 0 0 0 5px rgba(71, 85, 105, 0.12);
}

.status-dot.is-checking {
  background: #d97706;
  box-shadow: 0 0 0 5px rgba(217, 119, 6, 0.12);
}

.status-dot.is-online {
  background: var(--color-success);
  box-shadow: 0 0 0 5px rgba(21, 128, 61, 0.12);
}

.status-dot.is-offline {
  background: var(--color-destructive);
  box-shadow: 0 0 0 5px rgba(220, 38, 38, 0.12);
}

.status-value {
  color: var(--color-primary);
  font-size: 15px;
  font-weight: 700;
}

.checked-time {
  padding-left: 20px;
  color: var(--color-muted-foreground);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.status-card .status-message {
  margin: 0;
  padding-left: 20px;
  color: var(--color-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.quick-section,
.all-section {
  padding-top: 8px;
}

.quick-section {
  padding-bottom: 10px;
}

.all-section {
  margin-top: 18px;
  padding-top: 22px;
  border-top: 1px solid var(--color-border);
}

.home-about-entry {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  padding-bottom: 8px;
}

.home-about-entry :deep(.el-button) {
  color: var(--color-muted-foreground);
}

.section-heading {
  display: flex;
  align-items: end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}

h2 {
  margin: 0;
  color: var(--color-primary);
  font-size: 20px;
  letter-spacing: -0.02em;
}

.section-note {
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 12px;
}

.quick-card {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 16px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 12px;
  transition: border-color 200ms ease, box-shadow 200ms ease, transform 200ms ease;
}

.quick-card:hover {
  border-color: #94a3b8;
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.08);
  transform: translateY(-1px);
}

.quick-icon {
  color: var(--color-accent);
  font-size: 20px;
}

.quick-name {
  color: var(--color-primary);
  font-size: 14px;
  font-weight: 700;
}

.quick-desc {
  color: var(--color-muted-foreground);
  font-size: 12px;
  line-height: 1.6;
}

.quick-lock {
  position: absolute;
  top: 14px;
  right: 14px;
  color: #94a3b8;
}

.group-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 12px;
}

.group-card {
  padding: 16px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.group-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  color: var(--color-accent);
}

.group-header h3 {
  margin: 0;
  color: var(--color-primary);
  font-size: 14px;
  font-weight: 700;
}

.group-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.group-card--two-column .group-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  grid-template-rows: repeat(4, auto);
  grid-auto-flow: column;
  row-gap: 8px;
  column-gap: 12px;
}

.group-link {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 100%;
  min-height: 40px;
  padding: 8px 10px;
  color: var(--color-secondary);
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 10px;
  font-size: 13px;
  transition: background 200ms ease, border-color 200ms ease, box-shadow 200ms ease, color 200ms ease;
}

.group-link:hover {
  color: var(--color-accent);
  background: var(--color-muted);
  border-color: var(--color-accent);
  box-shadow: 0 6px 14px rgba(15, 23, 42, 0.08);
}

/* 数据转换三角拓扑：顶点标签 + 连线上的入口图标 */
.triangle-box {
  --triangle-size: 236px;

  position: relative;
  width: var(--triangle-size);
  height: calc(var(--triangle-size) * 0.822);
  margin: 4px auto 0;
}

.triangle-lines {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}

.triangle-edge {
  fill: none;
  stroke: var(--color-border);
  stroke-width: 1.5;
  transition: stroke 200ms ease, opacity 200ms ease;
}

.triangle-edge--end {
  marker-end: url(#triangle-arrow);
}

.triangle-edge.is-active {
  stroke: var(--color-accent);
}

.triangle-edge--end.is-active {
  marker-end: url(#triangle-arrow-active);
}

.triangle-edge.is-dimmed {
  opacity: 0.28;
}

.triangle-lines marker path {
  fill: var(--color-muted-foreground);
}

#triangle-arrow-active path {
  fill: var(--color-accent);
}

.vertex {
  position: absolute;
  padding: 4px 12px;
  color: var(--color-primary);
  font-family: Consolas, 'SFMono-Regular', Menlo, monospace;
  font-size: 12px;
  font-weight: 700;
  background: var(--color-muted);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  transform: translate(-50%, -50%);
}

.vertex-json {
  top: 11.34%;
  left: 50%;
}

.vertex-excel {
  top: 85.57%;
  left: 10.17%;
}

.vertex-sql {
  top: 85.57%;
  left: 89.83%;
}

.edge-entry {
  position: absolute;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  color: var(--color-secondary);
  font-size: 19px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 50%;
  box-shadow: 0 6px 14px rgba(15, 23, 42, 0.08);
  transform: translate(-50%, -50%);
  transition: color 200ms ease, background 200ms ease, border-color 200ms ease, box-shadow 200ms ease, opacity 200ms ease;
}

.edge-entry:hover,
.edge-entry:focus-visible,
.edge-entry.is-active {
  color: var(--color-accent);
  background: var(--color-muted);
  border-color: var(--color-accent);
  box-shadow: 0 8px 18px rgba(3, 105, 161, 0.16);
}

.edge-entry:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 3px;
}

.edge-entry.is-dimmed {
  opacity: 0.35;
}

.edge-direction {
  position: absolute;
  right: -5px;
  bottom: -3px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 19px;
  height: 19px;
  color: var(--color-card);
  font-size: 12px;
  background: var(--color-muted-foreground);
  border: 2px solid var(--color-card);
  border-radius: 50%;
  transition: background 200ms ease;
}

.edge-entry:hover .edge-direction,
.edge-entry:focus-visible .edge-direction,
.edge-entry.is-active .edge-direction {
  background: var(--color-accent);
}

.edge-je-a {
  top: 50.3%;
  left: 44.2%;
}

.edge-je-b {
  top: 43.9%;
  left: 17.2%;
}

.edge-es-a {
  top: 85.6%;
  left: 51.1%;
}

.edge-js-a {
  top: 47.2%;
  left: 68%;
}

.edge-je-a .edge-direction el-icon {
  transform: rotate(135deg);
}

.edge-je-b .edge-direction el-icon {
  transform: rotate(-45deg);
}

.edge-js-a .edge-direction el-icon {
  transform: rotate(45deg);
}

.edge-es-a .edge-direction el-icon {
  transform: rotate(0deg);
}

@media (max-width: 640px) {
  .triangle-box {
    --triangle-size: 220px;
  }
}

.group-lock {
  margin-left: auto;
  color: #94a3b8;
  font-size: 12px;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

@media (max-width: 980px) {
  .home-hero {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .home-hero {
    padding-top: 16px;
  }

  .section-heading {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
