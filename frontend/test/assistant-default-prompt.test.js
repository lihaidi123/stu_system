import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

test('assistant keeps the input empty instead of prefilling the default trend prompt', async () => {
  const workspace = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
  const assistant = await readFile(new URL('../src/AssistantView.vue', import.meta.url), 'utf8')

  assert.doesNotMatch(workspace, /请分析.*成绩趋势/)
  assert.doesNotMatch(workspace, /trendAssistantPrompt/)
  assert.doesNotMatch(workspace, /:initial-prompt=/)
  assert.doesNotMatch(assistant, /initialPrompt/)
})
