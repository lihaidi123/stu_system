import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

test('overview filter changes reload even before the first snapshot arrives', async () => {
  const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
  const start = source.indexOf('watch(() => [summaryFilters.termId, summaryFilters.classId, summaryFilters.courseId]')
  assert.notEqual(start, -1, 'overview filters must have a watcher')
  const end = source.indexOf('\n})', start)
  assert.notEqual(end, -1, 'overview filter watcher must close')
  const watcher = source.slice(start, end)

  assert.match(watcher, /if \(active\.value === 'overview'\)(?:\s*\{\s*loadView\(\)|\s*loadView\(\))/,
    'active overview must refresh on every filter change')
  assert.doesNotMatch(watcher, /summarySnapshot\.value/,
    'refresh eligibility must not depend on the previous snapshot')
  assert.match(watcher, /loadView\(\)/, 'filter changes must start a new scoped snapshot request')
})

test('overview snapshot loading is announced and disappears after a request settles', async () => {
  const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
  const overviewStart = source.indexOf('<template v-if="active === \'overview\'">')
  const overviewEnd = source.indexOf('<AssistantView', overviewStart)
  const overview = source.slice(overviewStart, overviewEnd)

  assert.match(overview, /v-if="loading"[^>]*role="status"[^>]*aria-live="polite"[^>]*>正在读取概览/,
    'the overview must announce its loading state to assistive technology')
  assert.match(overview, /v-if="overviewLoadError"[^>]*role="alert"/,
    'the loading announcement must coexist with the established failure alert')
})
