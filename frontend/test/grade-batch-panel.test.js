import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const panel = await readFile(new URL('../src/GradeBatchPanel.vue', import.meta.url), 'utf8')
const workspace = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('grade batch is an inline panel like student batch add, not a dialog', () => {
  assert.match(workspace, /import GradeBatchPanel from '\.\/GradeBatchPanel\.vue'/)
  assert.match(workspace, /<GradeBatchPanel v-if="canWriteGrades"[\s\S]*?@saved="loadView"/)
  assert.doesNotMatch(workspace, /batchDialog|batchRows|firstBatchStudentSelect/)
  assert.doesNotMatch(workspace, /<el-dialog[^>]*grade-batch-dialog/)
})

test('panel exposes count, add row, fieldset rows and full validation submit', () => {
  assert.match(panel, /<h2 id="grade-batch-title">批量录入成绩<\/h2>/)
  assert.match(panel, /\{\{ rows\.length \}\} \/ 1000 条/)
  assert.match(panel, /添加一行/)
  assert.match(panel, /<fieldset v-for="\(row, index\) in rows"/)
  assert.match(panel, /<legend>第 \{\{ index \+ 1 \}\} 条<\/legend>/)
  assert.match(panel, /完整校验并新增 \{\{ rows\.length \}\} 条成绩/)
  assert.match(panel, /rows\.value\.length >= 1000/)
})

test('panel validates every row and posts the batch payload', () => {
  assert.match(panel, /function validate\(\)/)
  assert.match(panel, /请补全第 \$\{index \+ 1\} 条成绩的学生、课程、学期、成绩和学分/)
  assert.match(panel, /api\.post\('\/grades\/batch', payload\)/)
  assert.match(panel, /emit\('saved', data\.data\)/)
  assert.match(panel, /已新增 \{\{ result\.created \}\} 条成绩/)
})

test('panel uses the student batch card layout and keeps content spacing', () => {
  assert.match(panel, /grid-template-columns: repeat\(3, minmax\(0, 1fr\)\)/)
  assert.match(panel, /@media \(max-width: 850px\)/)
  assert.match(css, /\.new-scroll > [^\{]*\.table-panel \+ \.grade-batch-panel[^\{]*\{[^}]*margin-top:\s*16px/s)
})
