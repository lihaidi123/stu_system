import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const styles = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('profile load failures persist with an accessible retry and loading announcement', () => {
  const loadStart = source.indexOf('async function loadView()')
  const catchStart = source.indexOf('} catch (err) {', loadStart)
  const catchEnd = source.indexOf('} finally {', catchStart)
  const catchBody = source.slice(catchStart, catchEnd)
  const loadBody = source.slice(loadStart, catchStart)
  const profileStart = source.indexOf('<section v-if="active === \'profile\'"')
  const profileEnd = source.indexOf('</section>', profileStart)
  const profilePanel = source.slice(profileStart, profileEnd)

  assert.match(catchBody, /active\.value === 'profile'\) pageLoadError\.value =/,
    'profile request errors must persist in page state instead of only showing a transient toast')
  assert.match(loadBody, /active\.value === 'profile'[\s\S]*contacts\.email = ''[\s\S]*contacts\.phone = ''[\s\S]*profile\.email = ''[\s\S]*profile\.phone = ''/,
    'profile refresh must clear old contact values before loading current server data')
  assert.match(profilePanel, /v-if="pageLoadError"[^>]*role="alert"[\s\S]*@click="loadView"[^>]*>重试/,
    'the profile failure state must expose an accessible retry action')
  assert.match(profilePanel, /v-if="loading"[^>]*role="status" aria-live="polite">正在读取个人资料…/,
    'the profile page must announce loading')
})

test('profile retry has a visible keyboard focus indicator', () => {
  assert.match(styles, /\.page-load-error \.el-button:focus-visible\s*\{[^}]*outline:\s*2px solid #7f241b;[^}]*outline-offset:\s*2px;/,
    'keyboard focus on retry must have a visible outline')
})
