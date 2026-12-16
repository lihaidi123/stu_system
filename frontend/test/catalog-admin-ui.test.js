import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')

function functionSource(name, nextName) {
  const start = source.indexOf(`function ${name}`) >= 0
    ? source.indexOf(`function ${name}`)
    : source.indexOf(`async function ${name}`)
  assert.notEqual(start, -1, `${name} must exist`)
  const end = nextName ? source.indexOf(`function ${nextName}`, start + 1) : source.length
  return source.slice(start, end === -1 ? source.length : end)
}

test('catalog directories show loading and empty states for all four ADMIN resources', () => {
  const start = source.indexOf('<section v-for="[kind, title, items] in [[')
  const end = source.indexOf('</section>', start)
  const directory = source.slice(start, end)

  assert.match(directory, /\['departments',[\s\S]*\['classes',[\s\S]*\['courses',[\s\S]*\['terms'/,
    'ADMIN directory must include departments, classes, courses, and terms')
  assert.match(directory, /v-loading="loading"/,
    'catalog tables must reflect the active request state')
  assert.match(directory, /:empty-text="`暂无\$\{catalogTitles\[kind\]\}`"/,
    'successful empty results must name the catalog resource instead of appearing as missing UI')
  assert.match(directory, /@click="openCatalogEditor\(kind, scope\.row\)"/,
    'each catalog item must expose its detail/edit action')
  assert.match(directory, /@click="deleteCatalogItem\(kind, scope\.row\)"/,
    'each catalog item must expose its protected delete action')
})

test('long catalog names and department affiliations expose overflow tooltips', () => {
  const start = source.indexOf('<section v-for="[kind, title, items] in [[')
  const end = source.indexOf('</section>', start)
  const directory = source.slice(start, end)
  assert.match(directory, /el-table-column prop="name"[^>]*show-overflow-tooltip/)
  assert.match(directory, /label="所属学院" min-width="150" show-overflow-tooltip/)
  assert.match(directory, /table-layout="fixed"/)
})

test('catalog detail loads by stable ID and keeps term code immutable', () => {
  const open = functionSource('openCatalogEditor', 'saveCatalogEdit')
  const draft = functionSource('catalogDraft', 'openCatalogEditor')
  const dialogStart = source.indexOf('<el-dialog v-model="catalogEditor.visible"')
  const dialogEnd = source.indexOf('</el-dialog>', dialogStart)
  const dialog = source.slice(dialogStart, dialogEnd)

  assert.match(open, /api\.get\(`\/admin\/\$\{kind\}\/\$\{row\.id\}`\)/,
    'details must be fetched from the resource ID route')
  assert.match(open, /catch \(error\)[\s\S]*catalogEditor\.visible = false[\s\S]*教学资料详情无法读取/,
    'a failed detail request must close the incomplete editor and report the failure')
  assert.match(draft, /name: item\.name/)
  assert.doesNotMatch(draft, /code\s*:/,
    'term code must never enter the editable draft')
  assert.match(dialog, /编码 \{\{ catalogEditor\.item\.code \}\}（创建后不可修改）/,
    'the immutable term code must remain visible as read-only identity')
  assert.doesNotMatch(dialog, /v-model="catalogEditor\.draft\.code"/,
    'there must be no term-code editor')
})

test('catalog saves send only kind-specific editable fields and preserve errors', () => {
  const save = functionSource('saveCatalogEdit', 'deleteCatalogItem')

  assert.match(save, /const body = \{ name: draft\.name \}/)
  assert.match(save, /kind === 'classes'[\s\S]*entryYear: draft\.entryYear, departmentId: draft\.departmentId/)
  assert.match(save, /kind === 'courses'[\s\S]*defaultCredits: draft\.defaultCredits, departmentId: draft\.departmentId/)
  assert.match(save, /kind === 'terms'[\s\S]*academicYear: draft\.academicYear, termOrder: draft\.termOrder/)
  assert.match(save, /api\.patch\(`\/admin\/\$\{kind\}\/\$\{item\.id\}`, body\)/)
  assert.doesNotMatch(save, /body\.code\s*=|code:\s*draft\./,
    'term edits must not submit an immutable code')
  assert.match(save, /catch \(error\)[\s\S]*资料更新失败/,
    'server conflict/validation messages must be retained in the user feedback')
})

test('catalog delete confirms first and surfaces reference-protection errors', () => {
  const remove = functionSource('deleteCatalogItem', 'onFileChange')

  assert.match(remove, /ElMessageBox\.confirm/,
    'the user must explicitly confirm deletion')
  assert.match(remove, /api\.delete\(`\/admin\/\$\{kind\}\/\$\{row\.id\}`\)/,
    'the delete request must target the selected stable resource ID')
  assert.match(remove, /catch \(error\)[\s\S]*error\.response\?\.data\?\.message\s*\|\|\s*error\.response\?\.data\?\.code/,
    'reference/conflict details must be visible after a rejected delete')
  assert.match(remove, /if \(await loadView\)|await loadView\(\)/,
    'the catalog list must refresh after a successful deletion')
})

test('every catalog directory paginates ten rows and exposes its own filters', () => {
  assert.match(source, /departments: \{ page: 1, pageSize: 10, total: 0 \}/)
  assert.match(source, /classes: \{ page: 1, pageSize: 10, total: 0 \}/)
  assert.match(source, /courses: \{ page: 1, pageSize: 10, total: 0 \}/)
  assert.match(source, /terms: \{ page: 1, pageSize: 10, total: 0 \}/)
  assert.match(source, /catalog-table-filters/)
  assert.match(source, /catalogFilters\[kind\]\.keyword/)
  assert.match(source, /catalogFilters\.classes\.entryYear/)
  assert.match(source, /catalogFilters\.terms\.academicYear/)
  assert.match(source, /@current-change="page => changeCatalogPage\(kind, page\)"/)
  assert.doesNotMatch(source, /class="table-panel catalog-filter-panel"/)
  assert.doesNotMatch(source, /class="foundation-more"/)
})

test('grade file import is part of the grade entry panel', () => {
  const entryStart = source.indexOf('id="grade-entry"')
  const entryEnd = source.indexOf('</section>', entryStart)
  const entry = source.slice(entryStart, entryEnd)
  assert.notEqual(entryStart, -1)
  assert.match(entry, /grade-import-section/)
  assert.match(entry, /选择成绩工作簿/)
  assert.match(entry, /导入成绩/)
  assert.match(entry, /grades-import-template\.xlsx/)
  assert.doesNotMatch(source, /class="table-panel grade-file-panel"/)
})
