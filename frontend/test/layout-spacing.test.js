import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')
const roleView = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const assistantView = await readFile(new URL('../src/AssistantView.vue', import.meta.url), 'utf8')
const accountLifecycle = await readFile(new URL('../src/AdminAccountLifecyclePanel.vue', import.meta.url), 'utf8')

test('catalog filters and stacked content panels keep explicit spacing', () => {
  assert.match(css, /\.catalog-filter-panel\s*\{[^}]*display:\s*grid[^}]*gap:\s*10px/s)
  assert.match(css, /\.new-scroll\s*>\s*\.foundation-actions-panel \+ \.table-panel/)
  assert.match(css, /\.new-scroll\s*>\s*\.table-panel \+ \.table-panel/)
  assert.match(css, /\.new-scroll\s*>\s*\.table-panel \+ \.student-batch-panel/)
  assert.match(css, /\.new-scroll\s*>\s*[^\{]*\.table-panel \+ \.student-batch-panel[^\{]*\{[^}]*margin-top:\s*16px/s)
})

test('dialog forms and student account batch dialog use spaced grids', () => {
  assert.match(css, /\.dialog-fields\s*\{[^}]*display:\s*grid[^}]*gap:\s*12px/s)
  assert.match(css, /\.dialog-fields label[^}]*\{[^}]*display:\s*grid[^}]*gap:\s*6px/s)
  assert.match(css, /\.student-account-batch-content\s*\{[^}]*display:\s*grid[^}]*gap:\s*14px/s)
  assert.match(css, /\.student-account-batch-mode\s*\{[^}]*display:\s*grid[^}]*gap:\s*8px/s)
  assert.match(css, /\.student-account-batch-picker\s*\{[^}]*display:\s*grid[^}]*gap:\s*8px/s)
})

test('every workspace dialog shares the app dialog chrome and control styling', () => {
  for (const source of [roleView, assistantView]) {
    const dialogs = [...source.matchAll(/<el-dialog\b[^>]*>/g)].map((match) => match[0])
    assert.ok(dialogs.length > 0)
    for (const dialog of dialogs) assert.match(dialog, /class="[^"]*\bworkspace-dialog\b/)
  }
  assert.match(css, /\.el-dialog\.workspace-dialog\s*\{[^}]*border-radius:\s*var\(--nw-radius\)/s)
  assert.match(css, /\.el-dialog\.workspace-dialog\s+\.el-dialog__title\s*\{[^}]*font-weight:\s*620/s)
  assert.match(css, /\.el-dialog\.workspace-dialog\s+\.el-input__wrapper[^}]*\{[^}]*border-radius:\s*12px/s)
  assert.match(css, /\.el-dialog\.workspace-dialog\s+\.el-button\s*\{[^}]*border-radius:\s*12px/s)
  assert.match(css, /\.el-dialog\.workspace-dialog\s+\.el-dialog__body\s*\{[^}]*max-height:[^}]*overflow-y:\s*auto/s)
  assert.match(css, /\.scope-section-heading\s*>\s*div\s*>\s*span/)
  assert.match(css, /\.field-actions\s*>\s*span/)
})

test('account lifecycle admin operations stack as separate full-width rows', () => {
  const rule = accountLifecycle.match(/\.account-lifecycle__admin-controls\s*\{[^}]*\}/s)?.[0] || ''
  assert.match(rule, /display:\s*grid/)
  assert.match(rule, /grid-template-columns:\s*minmax\(0,\s*1fr\)/)
  assert.match(rule, /gap:\s*12px/)
  assert.match(accountLifecycle, /\.account-lifecycle__operation\s*\{[^}]*padding:\s*12px[^}]*border:\s*1px solid var\(--account-line\)/s)
  assert.match(accountLifecycle, /\.account-lifecycle__operation\s+\.account-lifecycle__field\s*\{[^}]*padding:\s*0[^}]*border:\s*0/s)
})

test('profile center groups identity and contact fields and stacks panels on narrow screens', () => {
  assert.match(css, /\.profile-identity\s*\{[^}]*padding:\s*14px[^}]*border:\s*1px solid var\(--nw-line\)[^}]*border-radius:\s*12px/s)
  assert.match(css, /\.profile-fields\s*\{[^}]*grid-template-columns:\s*repeat\(2,\s*minmax\(0,\s*1fr\)\)[^}]*gap:\s*12px 14px/s)
  assert.match(css, /\.profile-fields\s*>\s*label:first-child,\s*\.profile-fields\s*>\s*\.field-actions\s*\{\s*grid-column:\s*1 \/ -1/s)
  assert.match(css, /@media \(max-width: 1080px\)\s*\{\s*\.profile-layout\s*\{\s*grid-template-columns:\s*minmax\(0,\s*1fr\)/s)
})

test('profile avatar remove action is a muted secondary control inside the identity card', () => {
  assert.match(roleView, /class="profile-avatar-remove"/)
  assert.match(css, /\.profile-identity \.profile-avatar-remove\s*\{[^}]*color:\s*var\(--nw-muted\)/s)
  assert.match(css, /\.profile-identity \.profile-avatar-remove:hover\s*\{[^}]*color:\s*#b42318/s)
})

test('dropdown poppers use the light theme and keep selected-hover items legible', () => {
  assert.match(css, /--el-bg-color-overlay:\s*#fff;\s*--el-text-color-regular:\s*#1d2923/s)
  assert.match(css, /\.el-select__popper \.el-select-dropdown__item\.is-selected\s*\{[^}]*color:\s*#174b3c[^}]*background:\s*#e9f1ec/s)
  assert.match(css, /\.el-select__popper \.el-select-dropdown__item\.is-selected\.is-hovering[^{]*\{[^}]*color:\s*#174b3c[^}]*background:\s*#dfece4/s)
})

test('request status bubbles keep status text vertically balanced', () => {
  assert.match(css, /\.assistant-message \.assistant-request-status\s*\{[^}]*display:\s*grid[^}]*gap:\s*4px/s)
  assert.match(css, /\.assistant-message \.assistant-request-status > p\s*\{[^}]*margin:\s*0/s)
  assert.match(css, /\.assistant-message \.assistant-request-status \.el-button\s*\{[^}]*padding:\s*0/s)
})

test('page title and avatar stay fixed while only the content area scrolls; assistant fills its panel', () => {
  assert.match(roleView, /<div class="new-page-title">[\s\S]*?<div class="new-scroll" :class="\{ 'is-assistant': active === 'assistant' \}">/)
  assert.match(css, /\.new-shell\s*\{[^}]*height:\s*100vh[^}]*overflow:\s*hidden/s)
  assert.match(css, /\.new-main\s*\{[^}]*display:\s*flex[^}]*flex-direction:\s*column/s)
  assert.match(css, /\.new-content\s*\{[^}]*display:\s*flex[^}]*flex-direction:\s*column[^}]*overflow:\s*hidden/s)
  assert.match(css, /\.new-page-title\s*\{[^}]*flex:\s*0 0 auto/s)
  assert.match(css, /\.new-scroll\s*\{[^}]*min-height:\s*0[^}]*overflow-y:\s*auto/s)
  assert.match(css, /\.new-scroll\.is-assistant\s*\{[^}]*overflow:\s*hidden/s)
  assert.match(css, /\.new-scroll\.is-assistant > \.assistant-layout\s*\{[^}]*flex:\s*1 1 auto[^}]*min-height:\s*0/s)
})
