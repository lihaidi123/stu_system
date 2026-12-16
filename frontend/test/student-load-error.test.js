import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')

test('student navigation has no directory view and routes self data through My Grades', () => {
  const menuStart = source.indexOf('const menuMap = {')
  const menuEnd = source.indexOf('\n}\nconst menus', menuStart)
  const studentMenu = source.slice(menuStart, menuEnd).split('\n').find(line => line.trim().startsWith('STUDENT:')) || ''

  assert.match(studentMenu, /\['grades', '我的成绩'/)
  assert.doesNotMatch(studentMenu, /\['students',/)
})

test('student directory distinguishes loading, empty, and failed results with retry', () => {
  const loadStart = source.indexOf('async function loadView()')
  const catchStart = source.indexOf('} catch (err) {', loadStart)
  const catchEnd = source.indexOf('} finally {', catchStart)
  const loadBody = source.slice(loadStart, catchStart)
  const catchBody = source.slice(catchStart, catchEnd)
  const studentStart = source.indexOf('<section v-if="active === \'students\'"')
  const studentEnd = source.indexOf('</section>', studentStart)
  const studentPanel = source.slice(studentStart, studentEnd)

  assert.match(loadBody, /active\.value === 'students'[\s\S]*rows\.value = \[\][\s\S]*paging\.total = 0/,
    'a student reload must discard stale rows and count before fetching')
  assert.match(catchBody, /active\.value === 'students'[\s\S]*pageLoadError\.value =/,
    'a student request failure must remain visible in page state')
  assert.match(catchBody, /active\.value === 'students'[\s\S]*rows\.value = \[\][\s\S]*paging\.total = 0/,
    'a failed student request must not leave stale records or totals')
  assert.match(studentPanel, /v-if="pageLoadError"[^>]*role="alert"[\s\S]*@click="loadView"[^>]*>重试/,
    'student failure state must provide an accessible retry action')
  assert.match(studentPanel, /loading \|\| pageLoadError \? '学生数量未知' : paging\.total/,
    'the count must not look like a successful zero while loading or failed')
  assert.match(studentPanel, /role="status" aria-live="polite">正在读取学生…/,
    'the student page must expose its loading state')
  assert.match(studentPanel, /:empty-text="loading \? '正在读取学生' : pageLoadError \? '学生数据无法读取' : '当前范围内没有学生'/,
    'the table must distinguish loading, failure, and a successful empty result')
})
