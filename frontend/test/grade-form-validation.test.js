import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const workspace = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')

test('grade required-field rejection announces the missing values and focuses the first invalid control', () => {
  const addStart = workspace.indexOf('async function addGrade()')
  const addEnd = workspace.indexOf('\n}\n', addStart)
  const addBody = workspace.slice(addStart, addEnd)
  assert.match(addBody, /gradeFormError\.value = `请填写/)
  assert.match(addBody, /await nextTick\(\)[\s\S]*updateGradeFormAccessibility\(missingFields\)[\s\S]*document\.querySelector\(missingFields\[0\]\.selector\)\?\.focus\(\)/)
  assert.match(workspace, /<p v-if="gradeFormError" id="grade-form-error"[^>]*role="alert">/)
  assert.match(workspace, /control\.setAttribute\('aria-invalid', 'true'\)[\s\S]*control\.setAttribute\('aria-describedby', 'grade-form-error'\)/)
})
