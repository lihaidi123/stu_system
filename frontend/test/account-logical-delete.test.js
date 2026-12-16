import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const workspace = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const panel = await readFile(new URL('../src/AdminAccountLifecyclePanel.vue', import.meta.url), 'utf8')

function functionSource(source, name, nextName) {
  const asyncStart = source.indexOf(`async function ${name}`)
  const start = asyncStart >= 0 ? asyncStart : source.indexOf(`function ${name}`)
  assert.notEqual(start, -1, `${name} must exist`)
  const end = nextName ? source.indexOf(`function ${nextName}`, start + 1) : source.length
  return source.slice(start, end === -1 ? source.length : end)
}

test('bound student accounts require an explicit unbind confirmation before logical delete', () => {
  const confirm = functionSource(panel, 'confirmRemove', 'saveRole')

  assert.match(confirm, /该账户仍绑定学生档案/, 'the confirmation must disclose that the student profile is still bound')
  assert.match(confirm, /先解除绑定/, 'the confirmation must disclose the unbind that precedes deletion')
  assert.match(confirm, /学生档案保留/, 'the confirmation must state that the profile itself is retained')
  assert.match(confirm, /emit\('remove', props\.account, Boolean\(studentId\.value\)\)/,
    'the remove event must carry whether the admin confirmed the explicit unbind')
})

test('account detail shows binding state and uses an in-page confirmation', () => {
  const confirm = functionSource(panel, 'confirmRemove', 'saveRole')
  const template = panel.slice(panel.indexOf('<template>'))

  assert.match(panel, /const studentId = computed\(\(\) => props\.account\?\.studentId \?\? props\.account\?\.student_id \?\? ''\)/,
    'both API row shapes must identify a bound student account')
  assert.match(template, /学生档案绑定[\s\S]*studentId \? '已绑定' : '未绑定'/,
    'student account details must expose the current binding state')
  assert.match(template, /allowDelete[^>]*@click="confirmRemove"/,
    'the logical delete action must still be rendered for deletable accounts')
  assert.match(confirm, /await ElMessageBox\.confirm\(message, '逻辑删除账户'/,
    'the explicit confirmation must be rendered in-page instead of relying on browser-native dialogs')
  assert.doesNotMatch(confirm, /window\.confirm/, 'browser dialog suppression must not be able to swallow the delete action')
})

test('logical delete unbinds a confirmed student account before calling DELETE', () => {
  const remove = functionSource(workspace, 'removeAdminAccount', 'changeAdminAccountControl')
  const unbindAt = remove.indexOf('await api.put(`/admin/students/${studentId}/account`, { accountId: null })')
  const deleteAt = remove.indexOf("await api.delete('/admin/accounts/' + account.id)")

  assert.notEqual(unbindAt, -1, 'the confirmed unbind must use the existing explicit student binding route')
  assert.notEqual(deleteAt, -1, 'the logical delete request must remain the account DELETE route')
  assert.ok(unbindAt < deleteAt, 'the account can only be deleted after its student binding was explicitly removed')
  assert.match(remove, /account\.studentId \?\? account\.student_id/,
    'the stable student id must be resolved from either row shape')
  assert.match(remove, /accountLifecycle\.account = \{ \.\.\.accountLifecycle\.account, studentId: null, student_id: null \}/,
    'the open detail panel must reflect the completed unbind if the later delete fails')
})

test('profile save keeps the account detail panel populated after the PATCH response', () => {
  const save = functionSource(workspace, 'saveAdminAccountProfile', 'removeAdminAccount')

  assert.match(save, /accountLifecycle\.account = data\.data\.account \|\| \{/,
    'a PATCH response without a replacement account row must not clear the open panel')
  assert.match(save, /\.\.\.accountLifecycle\.account,[\s\S]*realName: payload\.realName,[\s\S]*email: payload\.email,[\s\S]*phone: payload\.phone/,
    'the saved editable fields must be merged into the open panel as a fallback')
})
