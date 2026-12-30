<template>
  <el-dialog
    v-model="visible"
    title="功能说明"
    width="min(680px, 92vw)"
    append-to-body
    destroy-on-close
  >
    <div class="feature-info">
      <section v-for="section in sections" :key="section.title">
        <h3>{{ section.title }}</h3>
        <ul>
          <li v-for="item in section.items" :key="item">{{ item }}</li>
        </ul>
      </section>
    </div>
    <template #footer>
      <el-button type="primary" @click="visible = false">我知道了</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  modelValue: boolean
  kind: 'backup' | 'migration'
}>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const backupSections = [
  {
    title: '读库',
    items: [
      '通过 JDBC 读取数据库、表、视图及程序对象清单。',
      '行数支持元数据估算与 COUNT(*) 精确统计，大小使用数据库元数据统计值。',
    ],
  },
  {
    title: '导出',
    items: [
      '整库和部分表均导出为单个 SQL 文件；附加对象单独导出，文件由浏览器直接保存，不在服务端留存。',
      '读取列、类型、可空、默认值、主键和索引，再按目标方言拼接建表语句。',
      '数据使用游标分批读取并生成 INSERT，流式传输、边生成边下载。',
    ],
  },
  {
    title: '导入',
    items: [
      '只接受 .sql 文件，先扫描并拒绝 DROP、TRUNCATE 及无 WHERE 的删除或更新语句。',
      '目标表已存在时停止导入，不自动覆盖；连接密码全程加密传输、加密保存。',
      '失败时登记已创建的半成品，可到“数据库迁移比对”的失败残留页签检查和处理。',
    ],
  },
]

const migrationSections = [
  {
    title: '读库',
    items: [
      '通过 JDBC 与数据库元数据/系统表读取表清单、字段、主键、索引和注释。',
      '行数使用 COUNT(*) 统计；字段类型在生成建表 SQL 时按目标方言映射。',
    ],
  },
  {
    title: '比对',
    items: [
      '结构、行数与完整数据比对均为只读执行，不修改任何数据。',
      '结构比对逐项对齐字段类型、可空、默认值、主键和索引。',
      '完整数据比对按主键排序、分批读取并规范化计算摘要，只返回差异与有限样本。',
      '无主键表明确标记为不支持完整数据比对，不静默判定一致。',
    ],
  },
  {
    title: '迁移',
    items: [
      '仅允许 MySQL/TDSQL 或 PostgreSQL/GaussDB 同引擎族内迁移，跨引擎只读比对。',
      '迁移动作必须先通过预检确认，未通过预检不会执行任何写入。',
      '结构及结构+数据迁移先预检，列出目标表并由用户输入 DROP 后才删除重建。',
      '仅数据迁移要求目标表存在且为空；中途失败留下的新表会登记为可清理残留。',
    ],
  },
]

const sections = computed(() => props.kind === 'backup' ? backupSections : migrationSections)
</script>

<style scoped>
.feature-info {
  display: grid;
  gap: 18px;
  color: var(--color-secondary);
  line-height: 1.7;
}

.feature-info section {
  padding: 14px 16px;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.feature-info h3 {
  margin: 0 0 8px;
  color: var(--color-primary);
  font-size: 15px;
}

.feature-info ul {
  display: grid;
  gap: 5px;
  margin: 0;
  padding-left: 20px;
}
</style>
