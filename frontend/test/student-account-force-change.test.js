import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const app = await readFile(new URL('../src/App.vue', import.meta.url), 'utf8')
const forcedChange = await readFile(new URL('../src/ForcedPasswordChange.vue', import.meta.url), 'utf8')
const workspace = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')

test('forced-change accounts cannot mount a role workspace before the password is changed', () => {
  assert.match(app, /api\.get\('\/me\/profile'[\s\S]*mustChangePassword\.value = Boolean\(data\.data\.mustChangePassword\)/,
    'reloaded sessions must use current server state to detect temporary credentials')
  assert.match(app, /v-else-if="token && mustChangePassword"[\s\S]*ForcedPasswordChange/,
    'the forced password screen must take precedence over the role workspace')
  assert.match(app, /v-else-if="token"[\s\S]*RoleWorkspace/,
    'ordinary role navigation must mount only after the forced-change gate is clear')
})

test('forced password screen submits only the self-change route and clears no server guard early', () => {
  assert.match(forcedChange, /api\.put\('\/me\/password',\s*\{\s*oldPassword:\s*form\.currentPassword,\s*newPassword:\s*form\.newPassword/,
    'the temporary password is verified through the standard self-service password endpoint')
  assert.match(forcedChange, /form\.newPassword !== form\.confirmPassword/,
    'the user must confirm the new password before submitting')
  assert.match(forcedChange, /emit\('completed'\)/,
    'successful server password change must end in a re-login flow')
  assert.match(forcedChange, /api\.post\('\/auth\/logout'\)/,
    'the forced screen must retain the allowed logout path')
  assert.doesNotMatch(forcedChange, /localStorage\.setItem\([^\n]*(?:Password|password)/,
    'password values must not be persisted in browser storage')
})

test('administrator batch account UI sends one explicit selection mode and displays safe result counts', () => {
  assert.match(workspace, /api\.post\('\/admin\/student-accounts', body\)/,
    'the account UI must use the dedicated batch endpoint')
  assert.match(workspace, /allUnbound:\s*true[\s\S]*temporaryPassword/,
    'all-unbound generation must be explicit and carry the temporary password separately')
  assert.match(workspace, /studentIds:\s*studentAccountBatch\.selectedIds[\s\S]*temporaryPassword/,
    'selected generation must submit stable profile IDs')
  assert.match(workspace, /studentAccountBatch\.report\.created[\s\S]*studentAccountBatch\.report\.skipped[\s\S]*studentAccountBatch\.report\.failed/,
    'the page must report created, skipped, and failed counts')
  assert.match(workspace, /每批最多 1000 人/,
    'the selection UI must communicate the server-side batch cap')
  assert.match(workspace, /@opened="focusStudentAccountBatchMode"/,
    'opening the dialog must move keyboard focus into the modal before the user starts tabbing')
  assert.match(workspace, /function focusStudentAccountBatchMode\(\)[\s\S]*input\[type="radio"\].*focus\(\)/,
    'the first scope choice must be the initial keyboard focus target')
})
