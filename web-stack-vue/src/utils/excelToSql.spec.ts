import { describe, expect, it } from 'vitest'
import {
  buildColumnMappings,
  buildCreateTableStatements,
  buildSqlFile,
  buildSqlPreview,
  detectHeaderRow,
  escapeSqlIdentifier,
  escapeSqlString,
  extractTableData,
  generateInsertStatements,
  inferColumnType,
  normalizeColumnName,
  normalizeTableName,
} from './excelToSql'
import type { ColumnMapping, SourceSheet } from './excelToSql'

const sheet: SourceSheet = {
  name: 'Sheet1',
  rows: [
    ['员工信息导出'],
    ['工号', '姓名', '入职日期', '备注'],
    ['00123', "O'Reilly", '2024-01-02', '第一行'],
    [null, null, null, null],
    ['00456', '张三', '2024-03-04', null],
    ['   ', '', null, '  '],
  ],
}

describe('detectHeaderRow', () => {
  it('跳过单标题行并推荐真正的表头行', () => {
    expect(detectHeaderRow(sheet)).toBe(1)
  })

  it('整表都是数值数据时判定为无标题行', () => {
    expect(detectHeaderRow({ name: 's', rows: [['1', '2'], ['3', '4']] })).toBe(-1)
  })
})

describe('extractTableData', () => {
  it('按表头行抽取数据并忽略全空行', () => {
    const table = extractTableData(sheet, 1)
    expect(table.header).toEqual(['工号', '姓名', '入职日期', '备注'])
    expect(table.rowCount).toBe(2)
    expect(table.skippedBlankRows).toBe(2)
    expect(table.rows[0][0]).toBe('00123')
  })

  it('无标题行时生成 column_N 并包含首行数据', () => {
    const table = extractTableData({ name: 's', rows: [['a', 'b'], ['c', 'd']] }, -1)
    expect(table.header).toEqual(['column_1', 'column_2'])
    expect(table.rows).toEqual([['a', 'b'], ['c', 'd']])
  })
})

describe('normalizeColumnName', () => {
  it('规范化空白、非法字符与数字开头', () => {
    expect(normalizeColumnName('  user name ', 0)).toBe('user_name')
    expect(normalizeColumnName('金额(元)', 1)).toBe('金额_元')
    expect(normalizeColumnName('1st col', 2)).toBe('col_1st_col')
    expect(normalizeColumnName('', 3)).toBe('column_4')
  })
})

describe('inferColumnType', () => {
  it('安全整数推断为 BIGINT，前导零与超长整数不推断为整数', () => {
    expect(inferColumnType(['1', '-20']).type).toBe('BIGINT')
    expect(inferColumnType(['00123', '00456']).type).toBe('VARCHAR')
    expect(inferColumnType(['12345678901234567890']).type).toBe('TEXT')
  })

  it('小数推断为 DECIMAL 并计算精度', () => {
    expect(inferColumnType(['12.5', '100.25'])).toEqual({ type: 'DECIMAL', maxLength: 0, precision: 5, scale: 2 })
  })

  it('日期与日期时间识别', () => {
    expect(inferColumnType(['2024-01-02']).type).toBe('DATE')
    expect(inferColumnType(['2024-01-02 10:20:30']).type).toBe('DATETIME')
    expect(inferColumnType(['2024-02-30']).type).toBe('VARCHAR')
  })

  it('混合类型降级为 TEXT，空样本为 VARCHAR(255)', () => {
    expect(inferColumnType(['12', 'abc']).type).toBe('TEXT')
    expect(inferColumnType([null, '  '])).toEqual({ type: 'VARCHAR', maxLength: 255 })
  })
})

describe('buildColumnMappings', () => {
  it('重复列名自动追加序号', () => {
    const mappings = buildColumnMappings(['name', 'name', 'name'], [['a', 'b', 'c']])
    expect(mappings.map((item) => item.targetName)).toEqual(['name', 'name_2', 'name_3'])
  })
})

describe('转义与表名', () => {
  it('三种方言的标识符引用', () => {
    expect(escapeSqlIdentifier('a`b', 'mysql')).toBe('`a``b`')
    expect(escapeSqlIdentifier('a"b', 'postgresql')).toBe('"a""b"')
    expect(escapeSqlIdentifier('a"b', 'gaussdb-oracle')).toBe('"a""b"')
  })

  it('字符串转义覆盖单引号、反斜杠与 Emoji', () => {
    const value = "O'Reilly\\path\n😀"
    expect(escapeSqlString(value, 'mysql')).toBe("'O''Reilly\\\\path\n😀'")
    expect(escapeSqlString(value, 'postgresql')).toBe("'O''Reilly\\path\n😀'")
    expect(escapeSqlString(value, 'gaussdb-oracle')).toBe("'O''Reilly\\path\n😀'")
  })

  it('规范化表名', () => {
    expect(normalizeTableName(' 订单 明细 ')).toBe('订单_明细')
    expect(normalizeTableName('2024 orders')).toBe('t_2024_orders')
    expect(normalizeTableName('  ')).toBe('')
  })
})

const columns: ColumnMapping[] = buildColumnMappings(['工号', '姓名', '备注'], [['00123', "O'Reilly", null]])

describe('generateInsertStatements', () => {
  it('按批量大小拆分语句并排除未勾选字段', () => {
    const rows = [['00123', '张三', 'a'], ['00456', '李四', 'b'], ['00789', '王五', 'c']]
    const options = {
      dialect: 'mysql' as const,
      tableName: 'employee',
      nullForEmpty: false,
      batchSize: 2,
      columns: columns.map((item, index) => ({ ...item, include: index < 2 })),
    }
    const statements = generateInsertStatements(options, rows)
    expect(statements).toHaveLength(2)
    expect(statements[0]).toContain('INSERT INTO `employee` (`工号`, `姓名`) VALUES')
    expect(statements[0]).not.toContain('备注')
    expect(statements[0].split('),\n(').length - 1).toBe(1)
    expect(statements[1]).toContain("('00789', '王五')")
  })

  it('空值默认输出空字符串，可选 NULL', () => {
    const row = [['00123', null, null]]
    const base = { dialect: 'postgresql' as const, tableName: 't', batchSize: 200, columns }
    const empty = generateInsertStatements({ ...base, nullForEmpty: false }, row)[0]
    const nul = generateInsertStatements({ ...base, nullForEmpty: true }, row)[0]
    expect(empty).toContain("('00123', '', '')")
    expect(nul).toContain("('00123', NULL, NULL)")
  })

  it('GaussDB Oracle 兼容模式使用 DATE/TIMESTAMP 字面量且空值固定 NULL', () => {
    const dateColumns = buildColumnMappings(
      ['日期', '时间', '备注'],
      [['2024-01-02', '2024-01-02 10:20:30', 'x']],
    )
    const statement = generateInsertStatements({
      dialect: 'gaussdb-oracle',
      tableName: 'employee',
      nullForEmpty: false,
      batchSize: 200,
      columns: dateColumns,
    }, [['2024-01-02', '2024-01-02 10:20:30', '']])[0]
    expect(statement).toContain('INSERT INTO "employee" ("日期", "时间", "备注")')
    expect(statement).toContain("(DATE '2024-01-02', TIMESTAMP '2024-01-02 10:20:30', NULL)")
  })
})

describe('buildSqlFile 与 buildSqlPreview', () => {
  it('开启建表时 MySQL 生成带注释的 CREATE TABLE', () => {
    const ddlColumns = buildColumnMappings(['姓名', '余额', '入职日期'], [['张三', '12.50', '2024-01-02']])
    const statements = buildCreateTableStatements({
      dialect: 'mysql',
      tableName: 'employee',
      nullForEmpty: false,
      batchSize: 200,
      columns: ddlColumns,
      tableComment: '员工信息',
    })
    expect(statements).toHaveLength(1)
    expect(statements[0]).toContain('CREATE TABLE `employee` (')
    expect(statements[0]).toContain("`姓名` VARCHAR(64) COMMENT '姓名'")
    expect(statements[0]).toContain('`余额` DECIMAL(4,2) COMMENT')
    expect(statements[0]).toContain('ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT=\'员工信息\';')
    expect(statements[0]).not.toContain('DROP')
  })

  it('PostgreSQL 与 GaussDB Oracle 兼容模式使用独立注释语句和各自类型', () => {
    const ddlColumns: ColumnMapping[] = [
      { sourceIndex: 0, sourceHeader: '姓名', targetName: 'name', type: 'VARCHAR', maxLength: 100, include: true },
      { sourceIndex: 1, sourceHeader: '余额', targetName: 'balance', type: 'DECIMAL', maxLength: 0, precision: 18, scale: 2, include: true },
      { sourceIndex: 2, sourceHeader: '时间', targetName: 'created_at', type: 'DATETIME', maxLength: 0, include: true },
      { sourceIndex: 3, sourceHeader: '备注', targetName: 'remark', type: 'TEXT', maxLength: 0, include: true },
    ]
    const base = { tableName: 'employee', nullForEmpty: false, batchSize: 200, columns: ddlColumns, tableComment: '员工信息' }
    const pg = buildCreateTableStatements({ ...base, dialect: 'postgresql' })
    expect(pg[0]).toContain('"name" VARCHAR(100)')
    expect(pg[0]).toContain('"created_at" TIMESTAMP')
    expect(pg[0]).toContain('"remark" TEXT')
    expect(pg[0]).not.toContain('ENGINE=')
    expect(pg).toContain('COMMENT ON TABLE "employee" IS \'员工信息\';')
    expect(pg).toContain('COMMENT ON COLUMN "employee"."name" IS \'姓名\';')

    const oracle = buildCreateTableStatements({ ...base, dialect: 'gaussdb-oracle' })
    expect(oracle[0]).toContain('"name" VARCHAR2(100)')
    expect(oracle[0]).toContain('"balance" NUMBER(18,2)')
    expect(oracle[0]).toContain('"remark" CLOB')
    expect(oracle).toContain('COMMENT ON TABLE "employee" IS \'员工信息\';')
  })

  it('建表参数非法时拒绝生成', () => {
    const badLength = buildColumnMappings(['姓名'], [['张三']])
    badLength[0].maxLength = 70000
    expect(() => buildCreateTableStatements({
      dialect: 'mysql', tableName: 't', nullForEmpty: false, batchSize: 200, columns: badLength,
    })).toThrow('VARCHAR 长度')

    const badDecimal = buildColumnMappings(['金额'], [['12.50']])
    badDecimal[0].precision = 5
    badDecimal[0].scale = 6
    expect(() => buildCreateTableStatements({
      dialect: 'mysql', tableName: 't', nullForEmpty: false, batchSize: 200, columns: badDecimal,
    })).toThrow('小数位')
  })

  it('文件带 UTF-8 BOM 并以换行结尾', () => {
    const text = buildSqlFile(['INSERT INTO a VALUES (1);'])
    expect(text.charCodeAt(0)).toBe(0xfeff)
    expect(text.endsWith(';\n')).toBe(true)
  })

  it('预览只生成前 N 行并带说明注释', () => {
    const rows = [['1', 'a', null], ['2', 'b', null], ['3', 'c', null]]
    const preview = buildSqlPreview({
      dialect: 'mysql',
      tableName: 't',
      nullForEmpty: false,
      batchSize: 200,
      columns,
    }, rows, 2)
    expect(preview).toContain('预览前 2 行，共 3 行')
    expect(preview).not.toContain("'3'")
  })

  it('开启建表时预览按 CREATE TABLE 在前、INSERT 在后排列', () => {
    const preview = buildSqlPreview({
      dialect: 'mysql',
      tableName: 't',
      nullForEmpty: false,
      batchSize: 200,
      columns,
      includeCreateTable: true,
      tableComment: '测试表',
    }, [['1', 'a', null]], 50)
    expect(preview.indexOf('CREATE TABLE')).toBeGreaterThanOrEqual(0)
    expect(preview.indexOf('CREATE TABLE')).toBeLessThan(preview.indexOf('INSERT INTO'))
  })
})

