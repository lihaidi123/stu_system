import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const panel = await readFile(new URL('../src/AdminStudentBatchPanel.vue', import.meta.url), 'utf8')

test('batch student panel keeps only the section title and removes helper copy', () => {
  assert.match(panel, /<h2 id="student-batch-title">批量新增学生档案<\/h2>/)
  assert.doesNotMatch(panel, /档案维护/)
  assert.doesNotMatch(panel, /所有档案先完整校验/)
  assert.doesNotMatch(panel, /学生号、姓名和班级\/学院关系会由服务端再次校验/)
})
