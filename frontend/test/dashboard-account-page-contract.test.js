import test from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'

test('legacy DashboardView normalizes paged admin account responses before table binding', () => {
  const source = fs.readFileSync(new URL('../src/DashboardView.vue', import.meta.url), 'utf8')
  assert.match(source, /const accountPage = \(await api\.get\('\/admin\/accounts', \{ params: \{ \.\.\.accountFilters, page: 1, pageSize: 100 \} \}\)\)\.data\.data/)
  assert.match(source, /options\.accounts = Array\.isArray\(accountPage\) \? accountPage : \(accountPage\.items \|\| \[\]\)/)
  assert.match(source, /params: \{ \.\.\.accountFilters, page: 1, pageSize: 100 \}/)
})

test('NewWorkspace normalizes paged admin account responses before table binding', () => {
  const source = fs.readFileSync(new URL('../src/NewWorkspace.vue', import.meta.url), 'utf8')
  assert.match(source, /const accountPage = \(await api\.get\('\/admin\/accounts', \{ params: \{ \.\.\.accountFilter, page: 1, pageSize: 100 \} \}\)\)\.data\.data/)
  assert.match(source, /options\.accounts = Array\.isArray\(accountPage\) \? accountPage : \(accountPage\.items \|\| \[\]\)/)
})
