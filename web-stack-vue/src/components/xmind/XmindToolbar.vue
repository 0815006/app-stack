<template>
  <div class="editor-toolbar" role="toolbar" aria-label="思维导图编辑工具">
    <div class="tool-group">
      <el-button
        size="small"
        :disabled="!ready"
        title="添加子节点（Tab）"
        @click="emit('addChild')"
      >
        <el-icon aria-hidden="true"><DocumentAdd /></el-icon>
        子节点
      </el-button>
      <el-button
        size="small"
        :disabled="!ready"
        title="添加同级节点（Enter）"
        @click="emit('addSibling')"
      >
        <el-icon aria-hidden="true"><CirclePlus /></el-icon>
        同级节点
      </el-button>
      <el-button
        size="small"
        type="danger"
        plain
        :disabled="!ready"
        title="删除选中节点（Delete）"
        @click="emit('remove')"
      >
        <el-icon aria-hidden="true"><Delete /></el-icon>
        删除
      </el-button>
    </div>

    <span class="tool-divider" aria-hidden="true" />

    <div class="tool-group">
      <el-button size="small" :disabled="!ready" title="撤销（Ctrl+Z）" @click="emit('undo')">
        <el-icon aria-hidden="true"><RefreshLeft /></el-icon>
        撤销
      </el-button>
      <el-button size="small" :disabled="!ready" title="重做（Ctrl+Y）" @click="emit('redo')">
        <el-icon aria-hidden="true"><RefreshRight /></el-icon>
        重做
      </el-button>
    </div>

    <span class="tool-divider" aria-hidden="true" />

    <div class="tool-group zoom-group">
      <el-button
        circle
        size="small"
        :disabled="!ready"
        aria-label="缩小"
        title="缩小"
        @click="emit('zoomOut')"
      >
        <el-icon aria-hidden="true"><ZoomOut /></el-icon>
      </el-button>
      <span class="zoom-value" aria-live="polite">{{ zoomPercent }}%</span>
      <el-button
        circle
        size="small"
        :disabled="!ready"
        aria-label="放大"
        title="放大"
        @click="emit('zoomIn')"
      >
        <el-icon aria-hidden="true"><ZoomIn /></el-icon>
      </el-button>
      <el-button size="small" :disabled="!ready" title="适应画布" @click="emit('fit')">
        <el-icon aria-hidden="true"><Aim /></el-icon>
        适应
      </el-button>
      <el-button size="small" :disabled="!ready" title="重置视图" @click="emit('reset')">
        <el-icon aria-hidden="true"><Refresh /></el-icon>
        重置
      </el-button>
    </div>

    <div class="toolbar-spacer" />

    <div class="tool-group">
      <el-button
        size="small"
        :disabled="!ready"
        :aria-label="fullscreen ? '退出全屏' : '进入全屏'"
        :title="fullscreen ? '退出全屏（Esc）' : '进入全屏'"
        @click="emit('toggleFullscreen')"
      >
        <el-icon aria-hidden="true">
          <Close v-if="fullscreen" />
          <FullScreen v-else />
        </el-icon>
        {{ fullscreen ? '退出全屏' : '全屏' }}
      </el-button>
      <el-button
        type="primary"
        size="small"
        :loading="saving"
        :disabled="!ready || saving"
        @click="emit('save')"
      >
        <el-icon aria-hidden="true"><Check /></el-icon>
        保存
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import {
  Aim,
  Check,
  CirclePlus,
  Close,
  Delete,
  DocumentAdd,
  FullScreen,
  Refresh,
  RefreshLeft,
  RefreshRight,
  ZoomIn,
  ZoomOut,
} from '@element-plus/icons-vue'

defineProps<{
  ready: boolean
  saving: boolean
  zoomPercent: number
  fullscreen: boolean
}>()

const emit = defineEmits<{
  addChild: []
  addSibling: []
  remove: []
  undo: []
  redo: []
  zoomIn: []
  zoomOut: []
  fit: []
  reset: []
  save: []
  toggleFullscreen: []
}>()
</script>

<style scoped>
.editor-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 12px;
  background: var(--color-card);
  border-bottom: 1px solid var(--color-border);
}

.tool-group {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.tool-divider {
  width: 1px;
  height: 24px;
  background: var(--color-border);
}

.toolbar-spacer {
  flex: 1;
}

.zoom-value {
  min-width: 44px;
  color: var(--color-secondary);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  text-align: center;
}

@media (max-width: 760px) {
  .editor-toolbar {
    align-items: flex-start;
  }

  .tool-divider {
    display: none;
  }

  .toolbar-spacer {
    display: none;
  }
}
</style>
