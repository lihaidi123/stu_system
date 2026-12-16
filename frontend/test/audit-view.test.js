import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

import {
  auditActionLabel,
  auditOutcomeLabel,
  auditRoleLabel,
  auditTargetLabel,
  filterAuditRows,
  formatAuditTime,
} from '../src/audit-view.js'

const workspace = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

function functionSource(source, name, nextName) {
  const asyncStart = source.indexOf(`async function ${name}`)
  const start = asyncStart >= 0 ? asyncStart : source.indexOf(`function ${name}`)
  assert.notEqual(start, -1, `${name} must exist`)
  const end = nextName ? source.indexOf(`function ${nextName}`, start + 1) : source.length
  return source.slice(start, end === -1 ? source.length : end)
}

test('audit rows expose readable Chinese labels with safe raw-code fallbacks', () => {
  assert.equal(auditActionLabel('ACCOUNT_DELETE'), '删除账户')
  assert.equal(auditActionLabel('UNKNOWN_ACTION'), 'UNKNOWN_ACTION')
  assert.equal(auditRoleLabel('ADMIN'), '管理员')
  assert.equal(auditRoleLabel('UNKNOWN_ROLE'), 'UNKNOWN_ROLE')
  assert.equal(auditOutcomeLabel('SUCCESS'), '成功')
  assert.equal(auditOutcomeLabel('FAILURE'), '失败')
  assert.equal(auditTargetLabel('account', '9700'), '账户 #9700')
  assert.equal(auditTargetLabel('domain', 'students'), '学生档案')
  assert.equal(auditTargetLabel('ai_write_draft', 'draft-id'), 'AI 变更草稿 #draft-id')
  assert.equal(auditTargetLabel('system', null), '系统')
})

test('audit timestamps without an offset are treated as Asia/Shanghai and normalized', () => {
  assert.equal(formatAuditTime('2026-12-16T17:59:26.759777'), '2026-12-16 17:59:26')
  assert.equal(formatAuditTime('2026-12-16T09:59:26Z'), '2026-12-16 17:59:26')
  assert.equal(formatAuditTime('not-a-date'), 'not-a-date')
  assert.equal(formatAuditTime(null), '—')
})

test('operation-record filters match actor, action, target, result and trace metadata', () => {
  const rows = [
    {
      actor_name: '系统管理员', actor_id: 1, role: 'ADMIN', action: 'ACCOUNT_DELETE',
      target_type: 'account', target_id: '9700', outcome: 'SUCCESS', trace_id: 'trace-a',
    },
    {
      actor_name: null, actor_id: null, role: null, action: 'AUTH_LOGOUT',
      target_type: 'account', target_id: null, outcome: 'SUCCESS', trace_id: 'trace-b',
    },
    {
      actor_name: '张老师', actor_id: 2, role: 'TEACHER', action: 'GRADE_UPDATE',
      target_type: 'grade', target_id: '12', outcome: 'FAILURE', error_code: 'SCOPE_DENIED', trace_id: 'trace-c',
    },
  ]

  assert.equal(filterAuditRows(rows, {}).length, 3)
  assert.deepEqual(filterAuditRows(rows, { keyword: '删除账户' }).map(row => row.trace_id), ['trace-a'])
  assert.deepEqual(filterAuditRows(rows, { keyword: '账户 #9700' }).map(row => row.trace_id), ['trace-a'])
  assert.deepEqual(filterAuditRows(rows, { keyword: 'SCOPE_DENIED' }).map(row => row.trace_id), ['trace-c'])
  assert.deepEqual(filterAuditRows(rows, { keyword: 'trace-b' }).map(row => row.trace_id), ['trace-b'])
  assert.deepEqual(filterAuditRows(rows, { outcome: 'FAILURE', role: 'TEACHER' }).map(row => row.trace_id), ['trace-c'])
  assert.deepEqual(filterAuditRows(rows, { outcome: 'FAILURE', role: 'ADMIN' }), [])
})

test('ADMIN layout exposes the operation-record module and page title', () => {
  assert.match(workspace, /import \{[^}]*Tickets[^}]*\} from '@element-plus\/icons-vue'/, 'the navigation needs the Tickets icon')
  assert.match(workspace, /ADMIN: \[[^\n]*\['operations', '操作记录', Tickets\]/,
    'the ADMIN navigation must include the operation-record module')
  assert.match(workspace, /operations: '操作记录'/,
    'the page header must name the operation-record view')
  assert.doesNotMatch(workspace, /TEACHER: \[[^\n]*'operations'/,
    'the operation-record module is administrator-only')
})

test('operation records load through the administrator audit endpoint with visible states', () => {
  const load = functionSource(workspace, 'loadView', 'catalogPageParams')
  const auditLoad = load.slice(load.indexOf("if (active.value === 'operations' && isAdmin.value)"), load.indexOf("const optionResponse = await api.get('/scope/options')"))

  assert.match(auditLoad, /api\.get\('\/admin\/audit-events', \{ params: \{ limit: 500 \} \}\)/,
    'the view must read the existing redacted administrator audit endpoint')
  assert.match(load, /if \(active\.value === 'operations'\) auditRows\.value = \[\]/,
    'a refresh must not leave stale audit rows visible')
  assert.match(load, /active\.value === 'operations'[\s\S]*pageLoadError\.value = [\s\S]*auditRows\.value = \[\]/,
    'audit failures must persist in the page error state with no stale rows')

  const start = workspace.indexOf('<section v-if="active === \'operations\' && isAdmin"')
  const end = workspace.indexOf('</section>', start)
  const section = workspace.slice(start, end)
  assert.match(section, /pageLoadError[\s\S]*@click="loadView">重试/,
    'the audit view needs an accessible retry action')
  assert.match(section, /role="status"[\s\S]*正在读取操作记录/,
    'the audit view must announce its loading state')
  assert.match(section, /<el-table :data="pagedAuditRows"/,
    'operation records must be rendered as a table')
  assert.match(section, /loading \? '正在读取操作记录' : pageLoadError \? '操作记录无法读取' : auditRows\.length \? '当前筛选条件下没有操作记录' : '暂无操作记录'/,
    'filtering every loaded record must not be presented as an empty audit history')
  for (const label of ['时间', '操作者', '操作', '目标', '结果', '追踪号']) {
    assert.match(section, new RegExp(`label="${label}"`), `the table must show a ${label} column`)
  }
  assert.match(section, /class="account-table-scroll"/,
    'the wide audit table must scroll inside its own container')
  assert.match(section, /<el-pagination v-if="filteredAuditRows\.length > auditPaging\.pageSize"/,
    'filtered operation records must paginate in the browser')
  assert.match(section, /仅展示脱敏后的操作元数据，不包含密码、令牌或请求体/,
    'the page must state that audit metadata is redacted')
})

test('operation-record filters reset pagination and responsive styles preserve the layout', () => {
  assert.match(workspace, /filterAuditRows\(auditRows\.value, auditFilters\)/,
    'the table must filter the loaded operation records')
  assert.match(workspace, /watch\(\[\(\) => auditFilters\.keyword, \(\) => auditFilters\.outcome, \(\) => auditFilters\.role\][\s\S]*auditPaging\.page = 1/,
    'changing any filter must return the table to the first page')
  assert.match(css, /\.audit-filter-toolbar\s*\{[^}]*grid-template-columns:\s*minmax\(250px,\s*1fr\)\s+180px\s+160px/,
    'audit filters must use the shared three-column filter toolbar pattern')
  assert.match(css, /@media \(max-width: 900px\)[\s\S]*\.audit-filter-toolbar\s*\{[^}]*grid-template-columns:/,
    'audit filters must wrap on narrower layouts')
  assert.match(css, /\.audit-note\s*\{[^}]*color:\s*var\(--nw-muted\)/,
    'the audit note must use the shared muted style')
})
