import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const view = await readFile(new URL('../src/AssistantView.vue', import.meta.url), 'utf8')

test('loads persisted sessions on mount and refreshes them after a completed request', () => {
  assert.match(view, /onMounted\(\(\) => \{ loadSessions\(\) \}\)/)
  assert.match(view, /await readEvents\(response\.body, assistant, controller\.signal\)\s*\n\s*await loadSessions\(selectedId\.value\)/)
  assert.match(view, /sessions\.value = data\.data\.items/)
})

test('shows the generated session title in the sidebar and thread toolbar', () => {
  assert.match(view, /const current = sessions\.value\.find\(item => item\.conversationId === selectedId\.value\)/)
  assert.match(view, /current\?\.title && current\.title !== '新会话' \? current\.title : '小助手'/)
  assert.match(view, /<strong>\{\{ item\.title \|\| '新会话' \}\}<\/strong>/)
})
