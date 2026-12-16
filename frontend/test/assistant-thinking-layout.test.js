import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')
const view = await readFile(new URL('../src/AssistantView.vue', import.meta.url), 'utf8')

test('assistant bubbles stay left, user bubbles sit right, and message text is vertically balanced', () => {
  assert.match(css, /\.assistant-message\s*\{[^}]*flex:\s*0 0 auto[^}]*align-self:\s*flex-start[^}]*text-align:\s*left/s)
  assert.doesNotMatch(css.match(/\.assistant-message\s*\{[^}]*\}/s)?.[0] || '', /display:\s*flex|justify-content/)
  assert.match(css, /\.assistant-message\.from-user\s*\{[^}]*align-self:\s*flex-end/s)
  assert.match(css, /\.assistant-message\.is-thinking\s*\{[^}]*align-items:\s*center[^}]*text-align:\s*left/s)
  assert.match(css, /\.assistant-generating\s*\{[^}]*display:\s*inline-flex[^}]*justify-content:\s*flex-start/s)
  assert.match(css, /\.assistant-message \.assistant-generating\s*\{[^}]*margin:\s*0/s)
  assert.match(css, /\.assistant-answer\s*\{[^}]*margin-top:\s*0/s)
  assert.match(css, /\.assistant-message\s+\.assistant-answer\s*>\s*:first-child\s*\{[^}]*margin-top:\s*0/s)
  assert.match(css, /\.assistant-composer-tools\s*\{[^}]*bottom:\s*8px/s)
  assert.match(view, /class="assistant-generating" role="status"/)
})
