<template>
  <el-dialog
    v-model="visible"
    title="关于斯塔克工具"
    width="min(760px, 94vw)"
    append-to-body
    destroy-on-close
  >
    <div class="about-dialog">
      <section class="about-intro">
        <div class="brand-mark" aria-hidden="true">
          <img src="/stack-logo.svg" alt="" />
        </div>
        <div>
          <div class="about-title-row">
            <h3>斯塔克工具</h3>
            <el-tag size="small" effect="plain">v{{ appVersion }}</el-tag>
          </div>
          <p>面向内部使用的日常工具集合，覆盖格式化、数据转换、文本处理、编码加密和数据库维护。</p>
        </div>
      </section>

      <section class="developer-card">
        <div class="developer-heading">
          <span>维护人员</span>
          <span class="developer-name">陈东</span>
        </div>
        <p>如您对工具有改进建议或新功能想法，欢迎与维护人员交流，共同推动平台持续优化。</p>
      </section>

      <section class="about-section">
        <h4>技术栈</h4>
        <dl class="tech-list">
          <div v-for="item in techStack" :key="item.label">
            <dt>{{ item.label }}</dt>
            <dd>{{ item.value }}</dd>
          </div>
        </dl>
      </section>

      <section class="about-section">
        <div class="section-title-row">
          <h4>更多链接</h4>
        </div>
        <div class="system-links">
          <a
            v-for="item in systemLinks"
            :key="item.url"
            class="system-link"
            :href="item.url"
            :aria-label="`${item.title}，在新窗口打开`"
            target="_blank"
            rel="noopener noreferrer"
          >
            <span class="system-copy">
              <strong>{{ item.title }}</strong>
              <small>{{ item.port }} 端口</small>
            </span>
            <el-icon aria-hidden="true"><TopRight /></el-icon>
          </a>
        </div>
      </section>

      <section class="about-section">
        <h4>运行说明</h4>
        <ul class="runtime-notes">
          <li>格式化、转换和文本处理等公开工具优先在浏览器内完成。</li>
          <li>涉及文件持久化、数据库连接和迁移恢复的能力需要登录后使用。</li>
        </ul>
      </section>
    </div>
    <template #footer>
      <el-button type="primary" @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { TopRight } from '@element-plus/icons-vue'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const appVersion = '1.0.0'

const techStack = [
  { label: '前端', value: 'Vue 3.5 · TypeScript 5.7 · Vite 6 · Element Plus 2.9' },
  { label: '后端', value: 'Java 21 · Spring Boot 3.4 · MyBatis Plus 3.5' },
  { label: '数据与迁移', value: 'MySQL 8.4 LTS · Flyway' },
  { label: '文档与导图', value: 'SheetJS · Mammoth · simple-mind-map' },
] as const

const systemLinks = [
  { title: '赛博车间', port: '8082', url: 'http://22.188.9.15:8082' },
  { title: '测试资产库', port: '8085', url: 'http://22.188.9.15:8085' },
  { title: '性能测试专区', port: '8087', url: 'http://22.188.9.15:8087' },
  { title: '斯塔克工具', port: '8089', url: 'http://22.188.9.15:8089' },
] as const
</script>

<style scoped>
.about-dialog {
  display: grid;
  gap: 16px;
  color: var(--color-secondary);
}

.about-intro {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 14px;
  align-items: center;
  padding: 16px;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 52px;
  height: 52px;
  overflow: hidden;
  border-radius: 14px;
}

.brand-mark img {
  display: block;
  width: 100%;
  height: 100%;
}

.about-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.about-title-row h3,
.about-section h4 {
  margin: 0;
  color: var(--color-primary);
}

.about-title-row h3 {
  font-size: 17px;
}

.about-intro p,
.developer-card p {
  margin: 6px 0 0;
  color: var(--color-muted-foreground);
  font-size: 13px;
  line-height: 1.65;
}

.developer-card {
  padding: 14px 16px;
  background: color-mix(in srgb, var(--color-accent) 7%, var(--color-card));
  border: 1px solid color-mix(in srgb, var(--color-accent) 28%, var(--color-border));
  border-radius: 10px;
}

.developer-heading {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.developer-heading span {
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.developer-name {
  color: var(--color-primary);
  font-size: 15px;
  font-weight: 400;
}

.about-section {
  padding: 14px 16px;
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.about-section h4 {
  margin-bottom: 10px;
  font-size: 14px;
}

.section-title-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.section-title-row h4 {
  margin: 0;
}

.tech-list {
  display: grid;
  gap: 9px;
  margin: 0;
}

.tech-list > div {
  display: grid;
  grid-template-columns: 88px minmax(0, 1fr);
  gap: 12px;
  font-size: 13px;
  line-height: 1.6;
}

.tech-list dt {
  color: var(--color-muted-foreground);
}

.tech-list dd {
  margin: 0;
  color: var(--color-secondary);
}

.system-links {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.system-link {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  min-height: 56px;
  padding: 10px 12px;
  color: var(--color-secondary);
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 9px;
  transition: color 180ms ease, background 180ms ease, border-color 180ms ease;
}

.system-link:hover,
.system-link:focus-visible {
  color: var(--color-accent);
  background: var(--color-muted);
  border-color: var(--color-accent);
}

.system-link:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 2px;
}

.system-copy {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.system-copy strong,
.system-copy small {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.system-copy strong {
  color: var(--color-primary);
  font-size: 13px;
}

.system-copy small {
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.runtime-notes {
  display: grid;
  gap: 6px;
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 1.65;
}

@media (max-width: 620px) {
  .system-links {
    grid-template-columns: 1fr;
  }

  .tech-list > div {
    grid-template-columns: 1fr;
    gap: 2px;
  }

  .section-title-row {
    align-items: flex-start;
    flex-direction: column;
    gap: 4px;
  }
}
</style>
