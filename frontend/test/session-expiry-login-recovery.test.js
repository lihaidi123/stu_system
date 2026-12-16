import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const workspace = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const app = await readFile(new URL('../src/App.vue', import.meta.url), 'utf8')

test('401 recovery returns to login with an expiry message and retained identifier', () => {
  const catchStart = workspace.indexOf('} catch (err) {', workspace.indexOf('async function loadView()'))
  const catchEnd = workspace.indexOf('} finally {', catchStart)
  const catchBody = workspace.slice(catchStart, catchEnd)
  assert.match(catchBody, /err\.response\?\.status === 401[\s\S]*logOut\(user\.value\?\.username\s*\|\|\s*'',\s*false,\s*'登录已过期，请重新登录'\)/)

  const logoutStart = workspace.indexOf('async function logOut(')
  const logoutEnd = workspace.indexOf('\n}\n', logoutStart)
  const logoutBody = workspace.slice(logoutStart, logoutEnd)
  assert.match(logoutBody, /emit\('logout', identifier, expiryMessage\)/)

  assert.match(app, /function handleLogout\(identifier = '', expiryMessage = ''\)/)
  assert.match(app, /form.identifier = identifier[\s\S]*form.password = ''[\s\S]*error.value = expiryMessage/)
  const logoutHandlerStart = app.indexOf('function handleLogout(')
  const logoutHandlerEnd = app.indexOf('\n}', logoutHandlerStart)
  const logoutHandler = app.slice(logoutHandlerStart, logoutHandlerEnd)
  assert.doesNotMatch(logoutHandler, /captcha/i,
    'returning from the workspace must not request a removed challenge')

  const runStart = workspace.indexOf('async function run(action, successText, refresh = true)')
  const runEnd = workspace.indexOf('\n}\n', runStart)
  const runBody = workspace.slice(runStart, runEnd)
  assert.match(runBody, /err\.response\?\.status === 401[\s\S]*logOut\(user\.value\?\.username\s*\|\|\s*'',\s*false,\s*'登录已过期，请重新登录'\)/,
    'write-action 401s must use expired-session recovery too')
})

test('grade import uses the grade route outside Accounts and logs out on 401', () => {
  const importStart = workspace.indexOf('async function importFile()')
  const importEnd = workspace.indexOf('\n}\n', importStart)
  const importBody = workspace.slice(importStart, importEnd)
  assert.match(importBody, /const accountImport = active\.value === 'accounts' && isAdmin\.value/)
  assert.match(importBody, /const path = accountImport \? '\/admin\/accounts\/import' : '\/grades\/import'/)
  assert.match(importBody, /err\.response\?\.status === 401[\s\S]*logOut\(user\.value\?\.username\s*\|\|\s*'',\s*false,\s*'登录已过期，请重新登录'\)/)
})
