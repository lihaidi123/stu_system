import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('account-list request failure stays visible and cannot present stale rows as an empty result', () => {
  const catchStart = source.indexOf('} catch (err) {', source.indexOf('async function loadView()'))
  const catchEnd = source.indexOf('} finally {', catchStart)
  const catchBody = source.slice(catchStart, catchEnd)
  const accountSectionStart = source.indexOf('<section v-if="active === \'accounts\' && isAdmin"')
  const accountSectionEnd = source.indexOf('</section>', accountSectionStart)
  const accountSection = source.slice(accountSectionStart, accountSectionEnd)

  assert.match(catchBody, /pageLoadError\.value\s*=/, 'load errors must persist in page state')
  assert.match(catchBody, /active\.value === 'accounts'[\s\S]*options\.accounts\s*=\s*\[\]/,
    'failed account refresh must discard cached option rows')
  assert.match(catchBody, /active\.value === 'accounts'[\s\S]*rows\.value\s*=\s*\[\]/,
    'failed account refresh must also clear the table row cache')
  assert.match(accountSection, /role="alert"[\s\S]*<el-button[^>]*@click="loadView"[^>]*>重试/,
    'the account page must retain an accessible retry action')
  assert.match(accountSection, /pageLoadError\s*\?\s*'账户数未知'/,
    'an unavailable response must not be summarized as zero accounts')
  assert.match(accountSection, /:empty-text="loading\s*\?\s*'正在读取账户'[\s\S]*pageLoadError\s*\?\s*'账户数据无法读取'/,
    'the table empty state must distinguish loading, failure, and a successful empty query')
  for (const column of ['business_no', 'real_name', 'username', 'email', 'phone']) {
    assert.match(accountSection, new RegExp(`prop="${column}"[^>]*show-overflow-tooltip`),
      `${column} must expose its complete value when the account table clips it`)
  }
  assert.match(accountSection, /<div class="account-table-scroll">\s*<el-table/,
    'the wide account table must have its own horizontal scroll container')
  assert.match(css, /\.account-table-scroll\s*\{[^}]*min-width:\s*0[^}]*max-width:\s*100%[^}]*overflow-x:\s*auto/,
    'account-table overflow must be contained without widening the document')
  assert.match(css, /\.account-table-scroll\s*>\s*\.el-table\s*\{[^}]*width:\s*max-content\s*!important[^}]*max-width:\s*none\s*!important/,
    'the table must grow to its columns inside the local scroll container instead of clipping them')
})

test('global dark tooltips wrap long account identifiers within the viewport', () => {
  assert.match(css, /\.el-popper\.is-dark\.el-tooltip\s*\{[^}]*max-width:\s*min\(600px,\s*calc\(100vw\s*-\s*32px\)\)[^}]*white-space:\s*normal[^}]*overflow-wrap:\s*anywhere/s)
  const tableStart = source.indexOf('<div class="account-table-scroll">')
  const tableEnd = source.indexOf('</el-table>', tableStart)
  const accountTable = source.slice(tableStart, tableEnd)
  for (const column of ['business_no', 'real_name', 'username', 'email', 'phone']) {
    assert.match(accountTable, new RegExp(`prop="${column}"[^>]*show-overflow-tooltip`),
      `${column} must provide an overflow tooltip for its full value`)
  }
})

test('account list shows a loading status instead of a successful empty message while requesting', () => {
  const accountSectionStart = source.indexOf('<section v-if="active === \'accounts\' && isAdmin"')
  const accountSectionEnd = source.indexOf('</section>', accountSectionStart)
  const accountSection = source.slice(accountSectionStart, accountSectionEnd)

  assert.match(accountSection, /v-if="loading"[^>]*role="status"[^>]*>正在读取账户/,
    'the account page must expose an accessible loading status while its request is in flight')
  assert.match(accountSection, /:empty-text="loading\s*\?\s*'正在读取账户'[\s\S]*pageLoadError\s*\?\s*'账户数据无法读取'/,
    'the table must not present a successful empty result before loading completes')
  assert.match(accountSection, /loading\s*\?\s*'正在读取…'/,
    'the account count must not display zero while the new query is unresolved')
})

test('account reload clears previously loaded rows and count before the request resolves', () => {
  const loadStart = source.indexOf('async function loadView()')
  const catchStart = source.indexOf('} catch (err) {', loadStart)
  const loadBody = source.slice(loadStart, catchStart)

  assert.match(loadBody, /active\.value === 'students' \|\| active\.value === 'grades' \|\| active\.value === 'accounts'\)[\s\S]*rows\.value\s*=\s*\[\][\s\S]*paging\.total\s*=\s*0/,
    'an in-flight account refresh must not leave the previous account rows visible')
  assert.match(loadBody, /active\.value === 'accounts'\) options\.accounts\s*=\s*\[\]/,
    'an in-flight account refresh must clear the previous option snapshot too')
})
