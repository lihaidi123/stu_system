import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const app = await readFile(new URL('../src/App.vue', import.meta.url), 'utf8')

test('login submits only identifier and password without fetching a challenge', () => {
  assert.doesNotMatch(app, /captcha|验证码/i)
  assert.match(app, /api\.post\('\/auth\/login',\s*\{\s*identifier:\s*form\.identifier,\s*password:\s*form\.password\s*\}\)/)
})
