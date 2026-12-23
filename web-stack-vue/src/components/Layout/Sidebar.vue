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
        :default-active="activeMenu"
        :collapse="collapsed"
        :collapse-transition="false"
        router
      >
        <el-menu-item index="/home">
          <el-icon aria-hidden="true"><HomeFilled /></el-icon>
          <template #title>首页</template>
        </el-menu-item>
        <el-menu-item index="/format-xml">
          <el-icon aria-hidden="true"><Document /></el-icon>
          <template #title>格式化 XML</template>
        </el-menu-item>
        <el-menu-item index="/format-html">
          <el-icon aria-hidden="true"><Grid /></el-icon>
          <template #title>格式化 HTML</template>
        </el-menu-item>
        <el-menu-item index="/format-sql">
          <el-icon aria-hidden="true"><Tools /></el-icon>
          <template #title>格式化 SQL</template>
        </el-menu-item>
        <el-menu-item index="/format-json">
          <el-icon aria-hidden="true"><DataAnalysis /></el-icon>
          <template #title>格式化 JSON</template>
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
      </el-menu>
    </nav>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import {
  DArrowLeft,
  DArrowRight,
  DataAnalysis,
  Document,
  Grid,
  HomeFilled,
  Key,
  Refresh,
  Sort,
  Tools,
} from '@element-plus/icons-vue'

const collapsed = defineModel<boolean>({ default: false })
const route = useRoute()
const activeMenu = computed(() => route.path)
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
  border-right: 0;
  background: transparent;
}

:deep(.el-menu-item) {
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

@media (max-width: 640px) {
  .sidebar-header {
    min-height: 56px;
    padding-left: 14px;
  }
}
</style>
