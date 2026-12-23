<template>
  <div class="status-bar">
    <span>{{ currentTime }}</span>
    <span class="status-copyright">斯塔克工具 · Stack</span>
    <span>Login IP: {{ loginIp || '--' }}</span>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { getSystemInfo } from '@/api/system'

const currentTime = ref('')
const loginIp = ref('')
let timer: ReturnType<typeof setInterval> | null = null

function updateTime() {
  const now = new Date()
  const date = [now.getFullYear(), now.getMonth() + 1, now.getDate()]
    .map((value, index) => String(value).padStart(index === 0 ? 4 : 2, '0'))
    .join('-')
  const time = [now.getHours(), now.getMinutes(), now.getSeconds()]
    .map((value) => String(value).padStart(2, '0'))
    .join(':')
  currentTime.value = `${date} ${time}`
}

async function fetchSystemInfo() {
  try {
    const info = await getSystemInfo()
    loginIp.value = info.loginIp
  } catch {
    loginIp.value = ''
  }
}

onMounted(() => {
  updateTime()
  timer = setInterval(updateTime, 1000)
  void fetchSystemInfo()
})

onUnmounted(() => {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
})
</script>

<style scoped>
.status-bar {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 12px;
  height: 100%;
  padding: 0 16px;
  color: var(--color-muted-foreground);
  font-size: 12px;
  white-space: nowrap;
}

.status-bar > :last-child {
  text-align: right;
}

.status-copyright {
  color: var(--color-secondary);
}

@media (max-width: 720px) {
  .status-bar {
    grid-template-columns: 1fr auto;
  }

  .status-copyright {
    display: none;
  }
}
</style>
