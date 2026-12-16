import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')

test('profile avatar read failure does not turn a valid identity response into logout', () => {
  const mountStart = source.indexOf('onMounted(async () =>')
  const mountEnd = source.indexOf('\n})', mountStart)
  assert.notEqual(mountStart, -1, 'workspace mount initialization must exist')
  assert.notEqual(mountEnd, -1, 'workspace mount initialization must close')
  const mount = source.slice(mountStart, mountEnd)

  assert.match(mount, /api\.get\('\/me'\)[\s\S]*?catch[\s\S]*?logOut\(\)/,
    'a failed identity request must still clear the invalid local session')
  assert.match(mount, /await loadAvatarSafely\(\)/,
    'avatar retrieval must use its optional-data recovery instead of the identity failure path')
  assert.match(mount, /await loadView\(\)/,
    'the workspace must continue into its route data after avatar fallback')
})

test('profile refresh reports avatar failure without replacing the profile with a generic data error', () => {
  const loadStart = source.indexOf('async function loadView()')
  const profileStart = source.indexOf("if (active.value === 'profile')", loadStart)
  const profileEnd = source.indexOf("if (active.value === 'overview')", profileStart)
  const profileBranch = source.slice(profileStart, profileEnd)

  assert.match(profileBranch, /await loadAvatarSafely\(\)/,
    'loading profile identity should isolate an optional avatar read failure')
  assert.match(source, /async function loadAvatarSafely\(\)[\s\S]*?catch[\s\S]*?avatarUrl\.value\s*=\s*''[\s\S]*?notify\([^)]*头像暂时无法读取/s,
    'avatar failure should fall back to the default avatar with a specific warning')
})

test('repeated avatar failures do not stack duplicate warnings before recovery', () => {
  const helperStart = source.indexOf('async function loadAvatarSafely()')
  const helperEnd = source.indexOf('\n}', helperStart)
  const helper = source.slice(helperStart, helperEnd)
  assert.match(source, /let avatarReadWarningShown\s*=\s*false/,
    'the consecutive avatar failure episode should be tracked')
  assert.match(helper, /if\s*\(!avatarReadWarningShown\)[\s\S]*notify\(/,
    'the first failed request should announce the fallback once')
  assert.match(helper, /avatarReadWarningShown\s*=\s*true/,
    'subsequent failures before recovery should not repeat the same notification')
  assert.match(helper, /try\s*\{[\s\S]*loadAvatar\(\)[\s\S]*avatarReadWarningShown\s*=\s*false/,
    'a successful avatar read should reset the warning episode')
})
