import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')

test('download failures parse Blob envelopes and route 401 through expired-session recovery', () => {
  const start = source.indexOf('async function downloadFile(')
  const end = source.indexOf('\n}\n', start) + 2
  const download = source.slice(start, end)

  assert.match(download, /parseDownloadFailure\(err\)/,
    'download handler must decode the Blob response using the shared failure parser')
  assert.match(download, /failure\.expired[\s\S]*logOut\(user\.value\?\.username\s*\|\|\s*''\s*,\s*false\s*,\s*'登录已过期，请重新登录'\)/,
    'a 401 during a Blob download must revoke local session state and return to login')
  assert.match(download, /notify\(failure\.message\)/,
    'non-authentication download failures must show their actionable parsed message')
})
