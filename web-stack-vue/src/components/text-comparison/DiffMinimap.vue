<template>
  <div class="diff-minimap" @click="handleClick">
    <div ref="track" class="minimap-track">
      <div
        v-for="(block, idx) in colorBlocks"
        :key="idx"
        class="minimap-block"
        :style="block.style"
        :title="block.title"
      ></div>
      <!-- 视口指示器 -->
      <div class="minimap-viewport" :style="viewportStyle"></div>
    </div>
    <!-- 差异计数 -->
    <div class="minimap-stats">
      <span class="stat-item stat-added" :title="'新增 ' + stats.added + ' 行'">+{{ stats.added }}</span>
      <span class="stat-item stat-deleted" :title="'删除 ' + stats.deleted + ' 行'">-{{ stats.deleted }}</span>
      <span class="stat-item stat-modified" :title="'修改 ' + stats.modified + ' 行'">~{{ stats.modified }}</span>
    </div>
    <!-- 快速导航按钮 -->
    <div class="minimap-nav">
      <el-tooltip content="上一处差异 (↑)" placement="left">
        <button
          class="nav-btn"
          type="button"
          aria-label="上一处差异"
          :disabled="!hasDiffs"
          @click.stop="emit('prev-diff')"
        >
          <el-icon aria-hidden="true"><ArrowUp /></el-icon>
        </button>
      </el-tooltip>
      <el-tooltip content="下一处差异 (↓)" placement="left">
        <button
          class="nav-btn"
          type="button"
          aria-label="下一处差异"
          :disabled="!hasDiffs"
          @click.stop="emit('next-diff')"
        >
          <el-icon aria-hidden="true"><ArrowDown /></el-icon>
        </button>
      </el-tooltip>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import type { CSSProperties } from 'vue'
import { ArrowDown, ArrowUp } from '@element-plus/icons-vue'
import type { AlignedRow, DiffStats } from '@/utils/diffEngine'

interface Props {
  alignedLines: AlignedRow[]
  totalLines: number
  visibleStart: number
  visibleCount: number
  stats: DiffStats
}

interface ColorBlock {
  style: CSSProperties
  title: string
  lineIndex: number
}

const props = withDefaults(defineProps<Props>(), {
  alignedLines: () => [],
  totalLines: 0,
  visibleStart: 0,
  visibleCount: 30,
  stats: () => ({ added: 0, deleted: 0, modified: 0, equal: 0 }),
})

const emit = defineEmits<{
  (e: 'scroll-to', lineIndex: number): void
  (e: 'prev-diff'): void
  (e: 'next-diff'): void
}>()

const track = ref<HTMLDivElement | null>(null)
const trackHeight = ref(300)

const hasDiffs = computed(() => props.stats.added + props.stats.deleted + props.stats.modified > 0)

const colorBlocks = computed<ColorBlock[]>(() => {
  if (!props.alignedLines.length) return []
  const total = props.alignedLines.length
  const height = trackHeight.value || 300
  const blocks: ColorBlock[] = []
  const colorMap: Record<string, string> = {
    added: '#4caf50',
    deleted: '#f44336',
    modified: '#ff9800',
  }
  const titleMap: Record<string, string> = {
    added: '新增行',
    deleted: '待删除行',
    modified: '修改行',
  }
  // 合并连续相同类型块
  let i = 0
  while (i < total) {
    const type = props.alignedLines[i].type
    if (type === 'equal') { i++; continue }
    const start = i
    while (i < total && props.alignedLines[i].type === type) { i++ }
    const top = (start / total) * height
    const blockHeight = Math.max(2, ((i - start) / total) * height)
    blocks.push({
      style: {
        position: 'absolute',
        top: top + 'px',
        left: '0',
        right: '0',
        height: blockHeight + 'px',
        backgroundColor: colorMap[type] || '#999',
        borderRadius: '1px',
        cursor: 'pointer',
      },
      title: titleMap[type] + ' (行 ' + (start + 1) + '-' + i + ')',
      lineIndex: start,
    })
  }
  return blocks
})

const viewportStyle = computed<CSSProperties>(() => {
  if (!props.alignedLines.length) return { display: 'none' }
  const total = props.alignedLines.length
  const height = trackHeight.value || 300
  const top = (props.visibleStart / total) * height
  const viewportHeight = Math.max(20, (props.visibleCount / total) * height)
  return {
    position: 'absolute',
    top: top + 'px',
    left: '0',
    right: '0',
    height: viewportHeight + 'px',
    border: '1px solid #409eff',
    backgroundColor: 'rgba(64, 158, 255, 0.1)',
    borderRadius: '2px',
    pointerEvents: 'none',
  }
})

function updateTrackHeight(): void {
  if (track.value) {
    trackHeight.value = track.value.clientHeight || 300
  }
}

function handleClick(e: MouseEvent): void {
  if (!track.value || !props.alignedLines.length) return
  const rect = track.value.getBoundingClientRect()
  const y = e.clientY - rect.top
  const ratio = y / rect.height
  const lineIndex = Math.floor(ratio * props.alignedLines.length)
  emit('scroll-to', lineIndex)
}

onMounted(() => {
  updateTrackHeight()
  window.addEventListener('resize', updateTrackHeight)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', updateTrackHeight)
})
</script>

<style scoped>
.diff-minimap {
  width: 40px;
  display: flex;
  flex-direction: column;
  background: #f5f5f5;
  border-left: 1px solid #dcdfe6;
  user-select: none;
  flex-shrink: 0;
}
.minimap-track {
  flex: 1;
  position: relative;
  margin: 4px 4px;
  min-height: 100px;
  cursor: pointer;
}
.minimap-stats {
  padding: 4px 2px;
  text-align: center;
  font-size: 10px;
  line-height: 1.6;
  border-top: 1px solid #dcdfe6;
}
.stat-item {
  display: block;
  font-family: monospace;
  font-weight: 600;
}
.stat-added { color: #4caf50; }
.stat-deleted { color: #f44336; }
.stat-modified { color: #ff9800; }
.minimap-nav {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 4px 0;
  border-top: 1px solid #dcdfe6;
}
.nav-btn {
  width: 28px;
  height: 28px;
  border: 1px solid #dcdfe6;
  background: #fff;
  border-radius: 4px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 2px 0;
  font-size: 14px;
  color: #606266;
  transition: all 0.2s;
}
.nav-btn:hover:not(:disabled) {
  border-color: #409eff;
  color: #409eff;
  background: #ecf5ff;
}
.nav-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
</style>

