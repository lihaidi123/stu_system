import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('student maintenance update failures stay inline in the dialog and wrap long text', () => {
  const saveStart = source.indexOf('async function saveStudentAdminProfile()')
  const saveEnd = source.indexOf('\n}', saveStart)
  const save = source.slice(saveStart, saveEnd)
  assert.match(save, /studentAdminError\.value = error\.response\?\.data\?\.message \|\| '学生档案更新失败'/)
  assert.doesNotMatch(save, /notify\(error\.response\?\.data\?\.message\s*\|\|\s*'学生档案更新失败'\)/)
  assert.match(source, /<p v-if="studentAdminError" class="student-admin-error" role="alert">/)
  assert.match(css, /\.student-admin-error\s*\{[^}]*overflow-wrap:\s*anywhere/s)
  assert.match(source, /studentAdminDialog\.visible = false[\s\S]*await loadView\(\)/)
})
