<template>
  <span class="status-dot" :class="`is-${state}`" role="img" :aria-label="label">{{ symbol }}</span>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ state: 'checking' | 'ok' | 'error' | 'unknown' }>()

const label = computed(() => ({
  checking: '连接检测中',
  ok: '连接正常',
  error: '连接失败',
  unknown: '连接未检测',
})[props.state])

const symbol = computed(() => ({ checking: '◌', ok: '●', error: '●', unknown: '◌' })[props.state])
</script>

<style scoped>
.status-dot {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  font-size: 12px;
  line-height: 1;
  flex: 0 0 auto;
}

.is-ok {
  color: var(--color-success);
}

.is-error {
  color: var(--color-destructive);
}

.is-checking,
.is-unknown {
  color: var(--color-muted-foreground);
  font-size: 14px;
}
</style>
