import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const view = await readFile(new URL('../src/AssistantView.vue', import.meta.url), 'utf8')

test('restores persisted assistant answers as historical and keeps chart history re-queryable', () => {
  assert.match(view, /const hasAnswer = Boolean\(item\.responseText\)/)
  assert.match(view, /role: 'ASSISTANT', text: item\.responseText, status: item\.status, historical: true/)
  assert.match(view, /item\.chartBlocks\?\.length/)
  assert.match(view, /历史回答不可用。重新查询图表以获取当前数据。/)
  assert.match(view, /message\.historical[\s\S]*?历史回答，数据可能已变化/)
})

test('shows a safe notice for hidden scoped answers and keeps status bubbles only for unfinished requests', () => {
  assert.match(view, /const pending = \['QUEUED', 'RUNNING'\]\.includes\(item\.status\)/)
  assert.match(view, /if \(pending \|\| \['FAILED', 'CANCELLED'\]\.includes\(item\.status\)\) entries\.push/)
  assert.match(view, /item\.responseHidden/)
  assert.match(view, /当前权限或数据范围已变化，未直接回放/)
  assert.doesNotMatch(view, /if \(item\.role === 'USER'\) entries\.push/)
})

test('starts the composer at one row and lets longer drafts grow upward', () => {
  assert.match(view, /:rows="1" :autosize="\{ minRows: 1, maxRows: 8 \}"/)
})
