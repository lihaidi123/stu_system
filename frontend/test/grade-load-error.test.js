import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('grade query failures persist with retry and cannot show stale counts or rows as success', () => {
  const loadStart = source.indexOf('async function loadView()')
  const catchStart = source.indexOf('} catch (err) {', loadStart)
  const catchEnd = source.indexOf('} finally {', catchStart)
  const loadBody = source.slice(loadStart, catchStart)
  const catchBody = source.slice(catchStart, catchEnd)
  const gradesStart = source.indexOf('<section class="table-panel">', source.indexOf('<template v-if="active === \'grades\'>'))
  const gradesEnd = source.indexOf('</section>', gradesStart)
  const gradePanel = source.slice(gradesStart, gradesEnd)

  assert.match(loadBody, /active\.value === 'grades'[\s\S]*rows\.value = \[\][\s\S]*paging\.total = 0/,
    'a grade reload must clear stale rows and totals before waiting for the next response')
  assert.match(catchBody, /active\.value === 'grades'[\s\S]*pageLoadError\.value =[\s\S]*rows\.value = \[\][\s\S]*paging\.total = 0/,
    'a failed grade read must persist as an error and discard stale results')
  assert.match(gradePanel, /v-if="pageLoadError"[^>]*role="alert"[\s\S]*@click="loadView"[^>]*>重试/,
    'grade failure must offer an accessible retry action')
  assert.match(gradePanel, /:empty-text="loading\s*\?\s*'正在读取成绩'[\s\S]*pageLoadError\s*\?\s*'成绩数据无法读取'/,
    'table empty text must distinguish loading, failure, and successful empty results')
  assert.match(gradePanel, /pageLoadError\s*\?\s*'记录数未知'[\s\S]*loading\s*\?\s*'正在读取…'/,
    'the total must not report zero while loading or after failure')
})

test('grade table keeps every teacher column visible at the desktop content width', () => {
  const gradeStart = source.indexOf('<el-table class="grade-record-table"')
  const gradeEnd = source.indexOf('</el-table>', gradeStart)
  const gradeTable = source.slice(gradeStart, gradeEnd)
  const widths = [...gradeTable.matchAll(/(?:min-)?width="(\d+)"/g)].map(match => Number(match[1]))

  assert.notEqual(gradeStart, -1, 'the grade listing table must have a distinct class for layout checks')
  assert.ok(widths.length >= 8, 'the expected grade columns must declare stable widths')
  assert.ok(widths.reduce((total, width) => total + width, 0) <= 950,
    'teacher grade columns plus the fixed action column must fit the 981px desktop panel')
  assert.match(gradeTable, /prop="course_name"[^>]*show-overflow-tooltip/,
    'long course names must remain inspectable when their column is constrained')
  assert.match(gradeTable, /prop="term_name"[^>]*show-overflow-tooltip/,
    'long term names must remain inspectable when their column is constrained')
})

test('retry action in a pale error banner keeps readable text contrast', () => {
  assert.match(css, /\.page-load-error\s+\.el-button\.is-link\s*\{[^}]*color:\s*#[0-9a-fA-F]{6}/,
    'the link retry action must override the low-contrast default link color')
})
