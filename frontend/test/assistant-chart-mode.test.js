import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/AssistantView.vue', import.meta.url), 'utf8')

test('chat mode switch is sent to the server and locked during an active reply', () => {
  assert.match(source, /const chartEnabled = ref\(false\)/)
  assert.match(source, /generateChart: chartEnabled\.value/)
  assert.match(source, /v-model="chartEnabled"[^>]*:disabled="busy"/)
})
