<template>
  <div class="sidebar-container" :class="{ collapsed }">
    <div class="sidebar-header">
      <img class="logo-icon" src="/stack-logo.svg" alt="斯塔克工具" />
      <span v-show="!collapsed" class="logo-text">斯塔克工具</span>
      <button
        type="button"
        class="sidebar-toggle"
        :aria-label="collapsed ? '展开侧边栏' : '折叠侧边栏'"
        :title="collapsed ? '展开侧边栏' : '折叠侧边栏'"
        @click="collapsed = !collapsed"
      >
        <el-icon :size="16" aria-hidden="true">
          <DArrowRight v-if="collapsed" />
          <DArrowLeft v-else />
        </el-icon>
      </button>
    </div>

    <nav aria-label="主导航">
      <el-menu
        ref="menuRef"
        :default-active="activeMenu"
        :default-openeds="defaultOpeneds"
        :collapse="collapsed"
        :collapse-transition="false"
        popper-class="sidebar-menu-popper"
        router
      >
        <el-menu-item index="/home">
          <el-icon aria-hidden="true"><HomeFilled /></el-icon>
          <template #title>首页</template>
        </el-menu-item>
        <el-sub-menu index="/format-tools">
          <template #title>
            <el-icon aria-hidden="true"><MagicStick /></el-icon>
            <span>格式化工具</span>
          </template>
          <el-menu-item index="/format-html">
            <el-icon aria-hidden="true"><Monitor /></el-icon>
            <template #title>格式化 HTML</template>
          </el-menu-item>
          <el-menu-item index="/format-css">
            <el-icon aria-hidden="true"><Brush /></el-icon>
            <template #title>格式化 CSS</template>
          </el-menu-item>
          <el-menu-item index="/format-json">
            <el-icon aria-hidden="true"><Document /></el-icon>
            <template #title>格式化 JSON</template>
          </el-menu-item>
          <el-menu-item index="/format-yaml">
            <el-icon aria-hidden="true"><Tickets /></el-icon>
            <template #title>格式化 YAML</template>
          </el-menu-item>
          <el-menu-item index="/format-xml">
            <el-icon aria-hidden="true"><CollectionTag /></el-icon>
            <template #title>格式化 XML</template>
          </el-menu-item>
          <el-menu-item index="/format-sql">
            <el-icon aria-hidden="true"><Coin /></el-icon>
            <template #title>格式化 SQL</template>
          </el-menu-item>
          <el-menu-item index="/format-markdown">
            <el-icon aria-hidden="true"><Memo /></el-icon>
            <template #title>格式化 Markdown</template>
          </el-menu-item>
          <el-menu-item index="/format-csv">
            <el-icon aria-hidden="true"><List /></el-icon>
            <template #title>格式化 CSV</template>
          </el-menu-item>
        </el-sub-menu>
        <el-menu-item index="/json-to-excel">
          <el-icon aria-hidden="true"><Files /></el-icon>
          <template #title>JSON 转 Excel</template>
        </el-menu-item>
        <el-menu-item index="/excel-to-sql">
          <el-icon aria-hidden="true"><Coin /></el-icon>
          <template #title>Excel 转 SQL</template>
        </el-menu-item>
        <el-menu-item index="/excel-to-json">
          <el-icon aria-hidden="true"><Files /></el-icon>
          <template #title>Excel 转 JSON</template>
        </el-menu-item>
        <el-menu-item index="/json-to-sql">
          <el-icon aria-hidden="true"><DocumentCopy /></el-icon>
          <template #title>JSON 转 SQL</template>
        </el-menu-item>
        <el-menu-item index="/text-comparison">
          <el-icon aria-hidden="true"><DocumentCopy /></el-icon>
          <template #title>文本比对</template>
        </el-menu-item>
        <el-menu-item index="/text-extract">
          <el-icon aria-hidden="true"><Document /></el-icon>
          <el-icon v-if="requiresLogin('/text-extract')" class="menu-lock menu-lock--collapsed" aria-hidden="true">
            <Lock />
          </el-icon>
          <template #title>
            <span class="menu-title">
              <span>文本提取</span>
              <el-icon v-if="requiresLogin('/text-extract')" class="menu-lock" aria-hidden="true"><Lock /></el-icon>
              <span v-if="requiresLogin('/text-extract')" class="sr-only">，需登录后使用</span>
            </span>
          </template>
        </el-menu-item>
        <el-menu-item index="/config-converter">
          <el-icon aria-hidden="true"><Switch /></el-icon>
          <template #title>配置转换</template>
        </el-menu-item>
        <el-menu-item index="/xmind">
          <el-icon aria-hidden="true"><EditPen /></el-icon>
          <el-icon v-if="requiresLogin('/xmind')" class="menu-lock menu-lock--collapsed" aria-hidden="true">
            <Lock />
          </el-icon>
          <template #title>
            <span class="menu-title">
              <span>思维导图</span>
              <el-icon v-if="requiresLogin('/xmind')" class="menu-lock" aria-hidden="true"><Lock /></el-icon>
              <span v-if="requiresLogin('/xmind')" class="sr-only">，需登录后使用</span>
            </span>
          </template>
        </el-menu-item>
        <el-menu-item index="/encode-decode">
          <el-icon aria-hidden="true"><Refresh /></el-icon>
          <template #title>编码解码</template>
        </el-menu-item>
        <el-menu-item index="/number-base">
          <el-icon aria-hidden="true"><Sort /></el-icon>
          <template #title>进制转换</template>
        </el-menu-item>
        <el-menu-item index="/encrypt-tool">
          <el-icon aria-hidden="true"><Key /></el-icon>
          <template #title>加密解密</template>
        </el-menu-item>
        <el-sub-menu index="/db-tools">
          <template #title>
            <el-icon aria-hidden="true"><Coin /></el-icon>
            <span>数据库工具</span>
          </template>
          <el-menu-item index="/db-tools/backup">
            <el-icon aria-hidden="true"><Collection /></el-icon>
            <el-icon v-if="requiresLogin('/db-tools/backup')" class="menu-lock menu-lock--collapsed" aria-hidden="true">
              <Lock />
            </el-icon>
            <template #title>
              <span class="menu-title">
                <span>数据库备份恢复</span>
                <el-icon v-if="requiresLogin('/db-tools/backup')" class="menu-lock" aria-hidden="true"><Lock /></el-icon>
                <span v-if="requiresLogin('/db-tools/backup')" class="sr-only">，需登录后使用</span>
              </span>
            </template>
          </el-menu-item>
          <el-menu-item index="/db-tools/migrate">
            <el-icon aria-hidden="true"><Switch /></el-icon>
            <el-icon v-if="requiresLogin('/db-tools/migrate')" class="menu-lock menu-lock--collapsed" aria-hidden="true">
              <Lock />
            </el-icon>
            <template #title>
              <span class="menu-title">
                <span>数据库迁移比对</span>
                <el-icon v-if="requiresLogin('/db-tools/migrate')" class="menu-lock" aria-hidden="true"><Lock /></el-icon>
                <span v-if="requiresLogin('/db-tools/migrate')" class="sr-only">，需登录后使用</span>
              </span>
            </template>
          </el-menu-item>
        </el-sub-menu>
      </el-menu>
    </nav>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import {
  Brush,
  DArrowLeft,
  DArrowRight,
  Coin,
  Collection,
  CollectionTag,
  Document,
  DocumentCopy,
  EditPen,
  Files,
  HomeFilled,
  Key,
  List,
  Lock,
  MagicStick,
  Memo,
  Monitor,
  Refresh,
  Sort,
  Switch,
  Tickets,
} from '@element-plus/icons-vue'

const collapsed = defineModel<boolean>({ default: false })
const menuRef = ref<{ open: (index: string) => void } | null>(null)
const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const activeMenu = computed(() => route.path)
const formatToolPaths = new Set([
  '/format-xml',
  '/format-html',
  '/format-sql',
  '/format-json',
  '/format-yaml',
  '/format-css',
  '/format-markdown',
  '/format-csv',
])
const defaultOpeneds = formatToolPaths.has(route.path) ? ['/format-tools'] : []

watch(
  () => [route.path, collapsed.value] as const,
  ([path, isCollapsed]) => {
    if (!isCollapsed && formatToolPaths.has(path)) {
      menuRef.value?.open('/format-tools')
    }
  },
  { flush: 'post' },
)

function requiresLogin(path: string): boolean {
  return authStore.status === 'guest' && router.resolve(path).meta.requiresAuth === true
}
</script>

<style scoped>
.sidebar-container {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.sidebar-header {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 64px;
  padding: 0 12px 0 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
}

.logo-icon {
  width: 32px;
  height: 32px;
  flex: 0 0 auto;
}

.logo-text {
  min-width: 0;
  overflow: hidden;
  color: #fff;
  font-size: 16px;
  font-weight: 700;
  white-space: nowrap;
}

.sidebar-toggle {
  position: absolute;
  top: 50%;
  right: 10px;
  transform: translateY(-50%);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  padding: 0;
  color: #cbd5e1;
  cursor: pointer;
  background: transparent;
  border: 1px solid transparent;
  border-radius: 8px;
  transition: color 180ms ease, background-color 180ms ease, border-color 180ms ease;
}

.sidebar-toggle:hover {
  color: #fff;
  background: rgba(255, 255, 255, 0.08);
  border-color: rgba(255, 255, 255, 0.16);
}

.sidebar-container.collapsed .sidebar-header {
  justify-content: center;
  padding: 0;
}

.sidebar-container.collapsed .sidebar-toggle {
  top: 50%;
  right: auto;
  left: 50%;
  width: 40px;
  height: 40px;
  transform: translate(-50%, -50%);
  background: var(--color-primary);
  border-color: rgba(255, 255, 255, 0.2);
  opacity: 0;
  pointer-events: none;
}

.sidebar-container.collapsed .sidebar-header:hover .sidebar-toggle,
.sidebar-container.collapsed .sidebar-toggle:focus-visible {
  opacity: 1;
  pointer-events: auto;
}

.sidebar-container.collapsed .sidebar-toggle:hover,
.sidebar-container.collapsed .sidebar-toggle:focus-visible {
  color: var(--color-accent);
  background: var(--color-primary);
  border-color: var(--color-accent);
}

.el-menu {
  --el-menu-bg-color: transparent;
  --el-menu-text-color: #cbd5e1;
  --el-menu-hover-bg-color: rgba(255, 255, 255, 0.08);
  --el-menu-active-color: #fff;
  --el-menu-border-color: transparent;
  border-right: 0;
  background: transparent;
}

:deep(.el-sub-menu .el-menu) {
  background: rgba(2, 6, 23, 0.24);
}

:deep(.el-menu-item) {
  position: relative;
  color: #cbd5e1;
}

:deep(.el-menu-item:hover) {
  color: #fff;
  background: rgba(255, 255, 255, 0.08);
}

:deep(.el-menu-item.is-active) {
  color: #fff;
  background: var(--color-accent);
}

:deep(.el-sub-menu__title) {
  color: #cbd5e1;
}

:deep(.el-sub-menu__title:hover) {
  color: #fff;
  background: rgba(255, 255, 255, 0.08);
}

:deep(.el-sub-menu.is-active > .el-sub-menu__title) {
  color: #fff;
}

.menu-title {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.menu-title > span:first-child {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.menu-lock {
  width: 14px;
  height: 14px;
  flex: 0 0 auto;
  color: #93c5fd;
  font-size: 14px;
}

.menu-lock--collapsed {
  display: none;
}

.sidebar-container.collapsed :deep(.menu-lock--collapsed) {
  position: absolute;
  top: 8px;
  right: 8px;
  display: inline-flex;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  white-space: nowrap;
  clip: rect(0, 0, 0, 0);
  border: 0;
}

@media (max-width: 640px) {
  .sidebar-header {
    min-height: 56px;
    padding-left: 14px;
  }
}
</style>
