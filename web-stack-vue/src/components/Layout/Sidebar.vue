<template>
  <div class="sidebar-container">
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
        <el-icon :size="18" aria-hidden="true">
          <Expand v-if="collapsed" />
          <Fold v-else />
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
      </el-menu>
    </nav>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Expand, Fold, HomeFilled } from '@element-plus/icons-vue'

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
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  margin-left: auto;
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

.sidebar-container:has(.el-menu--collapse) .sidebar-header {
  flex-direction: column;
  justify-content: center;
  gap: 4px;
  min-height: 96px;
  padding: 8px 0;
}

.sidebar-container:has(.el-menu--collapse) .sidebar-toggle {
  margin-left: 0;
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
