<template>
  <div class="home-page">
    <section class="hero-section">
      <div class="hero-copy">
        <span class="eyebrow">STACK WORKSPACE</span>
        <h1>欢迎使用斯塔克工具</h1>
        <p>内部工具项目的统一工作台。当前脚手架仅保留系统健康检查，后续能力按工具边界逐步接入。</p>
      </div>

      <div class="status-card" aria-live="polite">
        <div class="status-heading">
          <span class="status-dot" :class="`is-${healthState}`" aria-hidden="true"></span>
          <div>
            <div class="status-label">后端服务</div>
            <div class="status-value">{{ statusTitle }}</div>
          </div>
        </div>
        <p class="status-message">{{ healthMessage }}</p>
        <div class="status-actions">
          <span v-if="lastChecked" class="checked-time">最近检查 {{ lastChecked }}</span>
          <el-button
            type="primary"
            :loading="healthState === 'checking'"
            :disabled="healthState === 'checking'"
            @click="checkHealth"
          >
            <el-icon v-if="healthState !== 'checking'" aria-hidden="true"><Refresh /></el-icon>
            重新检查
          </el-button>
        </div>
      </div>
    </section>

    <section class="foundation-section" aria-labelledby="foundation-title">
      <div class="section-heading">
        <div>
          <span class="eyebrow">PROJECT FOUNDATION</span>
          <h2 id="foundation-title">工程基线</h2>
        </div>
        <span class="service-address">/api/health · 端口 8099</span>
      </div>

      <div class="foundation-grid">
        <article class="foundation-card">
          <div class="card-index">01</div>
          <h3>前端应用</h3>
          <p>Vue 3.5、TypeScript、Vite 6 与 Element Plus，统一承载身份状态、路由和请求封装。</p>
          <div class="card-tags">
            <span>Vue 3</span>
            <span>TypeScript</span>
            <span>Vite 6</span>
          </div>
        </article>

        <article class="foundation-card">
          <div class="card-index">02</div>
          <h3>后端服务</h3>
          <p>Java 21 与 Spring Boot 3.4，提供统一响应、异常处理、服务端会话认证和健康检查。</p>
          <div class="card-tags">
            <span>Java 21</span>
            <span>Spring Boot</span>
            <span>MyBatis Plus</span>
          </div>
        </article>

        <article class="foundation-card">
          <div class="card-index">03</div>
          <h3>数据层</h3>
          <p>MySQL 8.4 数据库 stack_db，通过 Flyway 管理全部结构变更。</p>
          <div class="card-tags">
            <span>MySQL 8.4</span>
            <span>Flyway</span>
            <span>stack_db</span>
          </div>
        </article>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { getHealth } from '@/api/health'

type HealthState = 'checking' | 'online' | 'offline'

const healthState = ref<HealthState>('checking')
const healthMessage = ref('正在连接后端服务…')
const lastChecked = ref('')

const statusTitle = computed(() => {
  if (healthState.value === 'online') return '运行正常'
  if (healthState.value === 'offline') return '连接异常'
  return '正在检查'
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
    lastChecked.value = formatCheckTime()
  }
}

onMounted(() => {
  void checkHealth()
})
</script>

<style scoped>
.home-page {
  width: min(1180px, 100%);
  margin: 0 auto;
}

.hero-section {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(340px, 0.85fr);
  gap: clamp(24px, 4vw, 56px);
  align-items: center;
  padding: clamp(28px, 5vw, 64px) 0 clamp(32px, 5vw, 56px);
}

.eyebrow {
  display: inline-block;
  margin-bottom: 12px;
  color: var(--color-accent);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.16em;
}

h1,
h2,
h3,
p {
  margin-top: 0;
}

h1 {
  max-width: 720px;
  margin-bottom: 18px;
  color: var(--color-primary);
  font-size: clamp(34px, 5vw, 58px);
  line-height: 1.08;
  letter-spacing: -0.04em;
}

.hero-copy p {
  max-width: 660px;
  margin-bottom: 0;
  color: var(--color-muted-foreground);
  font-size: 16px;
  line-height: 1.8;
}

.status-card {
  padding: 24px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 16px;
  box-shadow: 0 16px 40px rgba(15, 23, 42, 0.08);
}

.status-heading {
  display: flex;
  align-items: center;
  gap: 14px;
}

.status-dot {
  width: 12px;
  height: 12px;
  flex: 0 0 auto;
  border-radius: 50%;
  box-shadow: 0 0 0 6px rgba(71, 85, 105, 0.12);
}

.status-dot.is-checking {
  background: #d97706;
  box-shadow: 0 0 0 6px rgba(217, 119, 6, 0.12);
}

.status-dot.is-online {
  background: var(--color-success);
  box-shadow: 0 0 0 6px rgba(21, 128, 61, 0.12);
}

.status-dot.is-offline {
  background: var(--color-destructive);
  box-shadow: 0 0 0 6px rgba(220, 38, 38, 0.12);
}

.status-label {
  margin-bottom: 2px;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.status-value {
  color: var(--color-primary);
  font-size: 20px;
  font-weight: 700;
}

.status-message {
  min-height: 44px;
  margin: 20px 0 24px;
  color: var(--color-secondary);
  line-height: 1.6;
}

.status-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.checked-time {
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.foundation-section {
  padding-top: 28px;
  border-top: 1px solid var(--color-border);
}

.section-heading {
  display: flex;
  align-items: end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.section-heading .eyebrow {
  margin-bottom: 6px;
}

h2 {
  margin-bottom: 0;
  color: var(--color-primary);
  font-size: 26px;
  letter-spacing: -0.02em;
}

.service-address {
  color: var(--color-muted-foreground);
  font-family: Consolas, 'SFMono-Regular', monospace;
  font-size: 12px;
}

.foundation-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.foundation-card {
  min-height: 220px;
  padding: 22px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 14px;
  transition: border-color 200ms ease, box-shadow 200ms ease;
}

.foundation-card:hover {
  border-color: #94a3b8;
  box-shadow: 0 12px 28px rgba(15, 23, 42, 0.07);
}

.card-index {
  margin-bottom: 24px;
  color: var(--color-accent);
  font-family: Consolas, 'SFMono-Regular', monospace;
  font-size: 12px;
  font-weight: 700;
}

h3 {
  margin-bottom: 10px;
  color: var(--color-primary);
  font-size: 18px;
}

.foundation-card p {
  min-height: 66px;
  margin-bottom: 18px;
  color: var(--color-muted-foreground);
  line-height: 1.65;
}

.card-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.card-tags span {
  padding: 5px 9px;
  color: var(--color-secondary);
  font-size: 12px;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 999px;
}

@media (max-width: 980px) {
  .hero-section {
    grid-template-columns: 1fr;
  }

  .foundation-grid {
    grid-template-columns: 1fr;
  }

  .foundation-card {
    min-height: 0;
  }

  .foundation-card p {
    min-height: 0;
  }
}

@media (max-width: 640px) {
  .hero-section {
    padding-top: 18px;
  }

  .section-heading {
    align-items: flex-start;
    flex-direction: column;
  }

  .status-card {
    padding: 18px;
  }

  .status-actions {
    align-items: flex-start;
    flex-direction: column-reverse;
  }
}
</style>
