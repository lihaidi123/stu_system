const task = await taskSpace(15)
const page = task.page('p2')
const reset = await (await fetch('http://127.0.0.1:8192/__qa/reset', { method: 'POST' })).json()
if (!reset.reset) throw new Error('TCP proxy did not reset cleanly')

await page.click('button[aria-label="新建会话"]')
await page.waitForTimeout(200)
await page.fill('textarea[aria-label="消息内容"]', '新建员工账户 Synthetic RST Teacher UI verified')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(() => [...document.querySelectorAll('.assistant-write-draft-card h3')]
  .some(item => item.innerText.includes('新增员工账户')), undefined, { timeout: 12000 })
const found = await page.evaluate(() => {
  const card = [...document.querySelectorAll('.assistant-write-draft-card')]
    .find(item => item.querySelector('h3')?.innerText.includes('新增员工账户'))
  if (card) card.id = 'qa-live-account-create-rst-final'
  return Boolean(card)
})
if (!found) throw new Error('Live API ACCOUNT_CREATE draft was not rendered')

await page.fill('#qa-live-account-create-rst-final input[aria-label="工号"]', 'SYN-LIVERST-COUNSELOR-04')
await page.fill('#qa-live-account-create-rst-final input[aria-label="登录用户名"]', 'synthetic-liverst-counselor-04')
await page.click('#qa-live-account-create-rst-final button')
await page.waitForFunction(() => !document.querySelector('#qa-live-account-create-rst-final input[aria-label="工号"]'), undefined, { timeout: 6000 })
await page.click('#qa-live-account-create-rst-final button')
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog input[aria-label="当前账户密码"]'), undefined, { timeout: 5000 })
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticAdmin!234')
await page.fill('input[aria-label="新账户临时密码"]', 'NewCounselor!234')
await page.click('.assistant-write-confirm-dialog button.el-button--primary')

let firstAttemptState = null
for (let attempt = 0; attempt < 100; attempt++) {
  firstAttemptState = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
  if (firstAttemptState.committedResponsesReset === 1) break
  await new Promise(resolve => setTimeout(resolve, 100))
}
if (firstAttemptState.executeRequests !== 1 || firstAttemptState.committedResponsesReset !== 1) {
  throw new Error(`First API result did not commit and reset as expected: ${JSON.stringify(firstAttemptState)}`)
}
await page.waitForFunction(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  return dialog?.innerText.includes('重试会复用原确认和请求标识')
}, undefined, { timeout: 8000 })
const uncertainState = await page.evaluate(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  return {
    dialogOpen: Boolean(dialog),
    alert: dialog?.querySelector('[role="alert"]')?.innerText || '',
    retryReminder: dialog?.innerText.includes('重试会复用原确认和请求标识') || false,
    temporaryPasswordReminder: dialog?.innerText.includes('请重新输入临时密码') || false,
    passwordsEmpty: [...(dialog?.querySelectorAll('input[type="password"]') || [])].every(input => !input.value),
    retryDisabled: dialog?.querySelector('button.el-button--primary')?.disabled,
  }
})
if (!uncertainState.dialogOpen || !uncertainState.retryReminder || !uncertainState.temporaryPasswordReminder
  || !uncertainState.passwordsEmpty || !uncertainState.retryDisabled) {
  throw new Error(`UI recovery state after live TCP reset is wrong: ${JSON.stringify(uncertainState)}`)
}
const uncertainScreenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-live-rst-uncertain-2026-12-14.png' })

await page.fill('input[aria-label="新账户临时密码"]', 'NewCounselor!234')
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
let heldReplayState = null
for (let attempt = 0; attempt < 100; attempt++) {
  heldReplayState = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
  if (heldReplayState.replayAwaitingRelease) break
  await new Promise(resolve => setTimeout(resolve, 100))
}
if (heldReplayState.executeRequests !== 2 || !heldReplayState.replayAwaitingRelease) {
  throw new Error(`UI retry did not reach the second held API response: ${JSON.stringify(heldReplayState)}`)
}
const beforeRelease = await page.evaluate(() => ({
  stillOpen: Boolean(document.querySelector('.assistant-write-confirm-dialog')),
  hasLoadingAction: Boolean(document.querySelector('.assistant-write-confirm-dialog button.el-button--primary.is-loading')),
}))
if (!beforeRelease.stillOpen) throw new Error(`Retry dialog closed before proxy released the backend result: ${JSON.stringify(beforeRelease)}`)
const released = await (await fetch('http://127.0.0.1:8192/__qa/release-replay', { method: 'POST' })).json()
if (!released.released || released.statusCode !== 200) throw new Error(`Proxy could not release the successful stored replay: ${JSON.stringify(released)}`)

await page.waitForFunction(() => document.querySelector('#qa-live-account-create-rst-final .assistant-write-result')?.innerText.includes('已执行'), undefined, { timeout: 8000 })
await page.waitForFunction(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  const rect = dialog?.getBoundingClientRect()
  return !dialog || !rect || rect.width === 0 || rect.height === 0
}, undefined, { timeout: 5000 })
const finalState = await page.evaluate(() => {
  const card = document.querySelector('#qa-live-account-create-rst-final')
  const messages = document.querySelector('.assistant-messages')
  if (messages) messages.scrollTop = messages.scrollHeight
  return {
    completed: card?.innerText.includes('已执行') || false,
    supplementHidden: !card?.querySelector('.assistant-draft-inputs'),
    passwordsEmpty: [...document.querySelectorAll('input[type="password"]')].every(input => !input.value),
    cardText: card?.innerText || '',
  }
})
const finalProxyState = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
if (!finalState.completed || !finalState.supplementHidden || !finalState.passwordsEmpty
  || finalProxyState.executeRequests !== 2 || finalProxyState.committedResponsesReset !== 1) {
  throw new Error(`Live retry terminal state mismatch: ${JSON.stringify({ finalState, finalProxyState })}`)
}
const completedScreenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-live-rst-executed-2026-12-14.png' })
console.log({ taskSpaceId: task.spaceId, firstAttemptState, uncertainState, heldReplayState,
  beforeRelease, released, finalProxyState, finalState, screenshots: [uncertainScreenshot, completedScreenshot] })
