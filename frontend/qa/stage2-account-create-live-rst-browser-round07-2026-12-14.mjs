const task = await taskSpace(15)
const page = task.page('p2')
const reset = await (await fetch('http://127.0.0.1:8192/__qa/reset', { method: 'POST' })).json()
if (!reset.reset) throw new Error('TCP proxy reset failed')

await page.click('button[aria-label="新建会话"]')
await page.waitForTimeout(150)
await page.fill('textarea[aria-label="消息内容"]', '新建员工账户 Synthetic RST Teacher Explicit Retry')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(() => [...document.querySelectorAll('.assistant-write-draft-card h3')]
  .some(item => item.innerText.includes('新增员工账户')), undefined, { timeout: 12000 })
const found = await page.evaluate(() => {
  const card = [...document.querySelectorAll('.assistant-write-draft-card')]
    .find(item => item.querySelector('h3')?.innerText.includes('新增员工账户'))
  if (card) card.id = 'qa-live-account-create-rst-round07'
  return Boolean(card)
})
if (!found) throw new Error('Live API ACCOUNT_CREATE draft is missing')
await page.fill('#qa-live-account-create-rst-round07 input[aria-label="工号"]', 'SYN-LIVERST-COUNSELOR-05')
await page.fill('#qa-live-account-create-rst-round07 input[aria-label="登录用户名"]', 'synthetic-liverst-counselor-05')
await page.click('#qa-live-account-create-rst-round07 button')
await page.waitForFunction(() => !document.querySelector('#qa-live-account-create-rst-round07 input[aria-label="工号"]'), undefined, { timeout: 6000 })
await page.click('#qa-live-account-create-rst-round07 button')
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog input[aria-label="当前账户密码"]'), undefined, { timeout: 5000 })
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticAdmin!234')
await page.fill('input[aria-label="新账户临时密码"]', 'NewCounselor!234')
await page.press('input[aria-label="新账户临时密码"]', 'Enter')

let firstAttempt = null
for (let attempt = 0; attempt < 100; attempt++) {
  firstAttempt = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
  if (firstAttempt.committedResponsesReset === 1) break
  await new Promise(resolve => setTimeout(resolve, 100))
}
if (firstAttempt.executeRequests !== 1 || firstAttempt.committedResponsesReset !== 1) {
  throw new Error(`Expected one client request before the reset UI is handled: ${JSON.stringify(firstAttempt)}`)
}
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog')?.innerText.includes('重试会复用原确认和请求标识'), undefined, { timeout: 8000 })
const uncertain = await page.evaluate(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  return {
    visible: Boolean(dialog?.getBoundingClientRect().height),
    alert: dialog?.querySelector('[role="alert"]')?.innerText || '',
    hasRetryReminder: dialog?.innerText.includes('重试会复用原确认和请求标识') || false,
    hasPasswordReminder: dialog?.innerText.includes('请重新输入临时密码') || false,
    passwordsEmpty: [...(dialog?.querySelectorAll('input[type="password"]') || [])].every(input => !input.value),
    retryDisabled: dialog?.querySelector('button.el-button--primary')?.disabled,
  }
})
if (!uncertain.visible || !uncertain.hasRetryReminder || !uncertain.hasPasswordReminder
  || !uncertain.passwordsEmpty || !uncertain.retryDisabled) throw new Error(`RST recovery UI mismatch: ${JSON.stringify(uncertain)}`)
const uncertainScreenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-live-rst-uncertain-2026-12-14.png' })

await page.fill('input[aria-label="新账户临时密码"]', 'NewCounselor!234')
await page.press('input[aria-label="新账户临时密码"]', 'Enter')
let held = null
for (let attempt = 0; attempt < 100; attempt++) {
  held = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
  if (held.replayAwaitingRelease) break
  await new Promise(resolve => setTimeout(resolve, 100))
}
if (held.executeRequests !== 2 || !held.executeRequestIdsMatch || !held.replayAwaitingRelease) {
  throw new Error(`The explicit UI retry did not replay the original request identity: ${JSON.stringify(held)}`)
}
const pending = await page.evaluate(() => ({
  dialogVisible: Boolean(document.querySelector('.assistant-write-confirm-dialog')?.getBoundingClientRect().height),
  retryButtonDisabled: document.querySelector('.assistant-write-confirm-dialog button.el-button--primary')?.disabled,
}))
if (!pending.dialogVisible || !pending.retryButtonDisabled) throw new Error(`Expected retry to wait for saved result: ${JSON.stringify(pending)}`)
const release = await (await fetch('http://127.0.0.1:8192/__qa/release-replay', { method: 'POST' })).json()
if (!release.released || release.statusCode !== 200) throw new Error(`Could not release original stored HTTP result: ${JSON.stringify(release)}`)

await page.waitForFunction(() => document.querySelector('#qa-live-account-create-rst-round07 .assistant-write-result')?.innerText.includes('已执行'), undefined, { timeout: 8000 })
await page.evaluate(() => {
  const panel = document.querySelector('.assistant-messages')
  if (panel) panel.scrollTop = panel.scrollHeight
})
const finalState = await page.evaluate(() => {
  const card = document.querySelector('#qa-live-account-create-rst-round07')
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  const rect = dialog?.getBoundingClientRect()
  return {
    done: card?.innerText.includes('已执行') || false,
    supplementHidden: !card?.querySelector('.assistant-draft-inputs'),
    dialogClosed: !dialog || !rect || rect.width === 0 || rect.height === 0,
    passwordsEmpty: [...document.querySelectorAll('input[type="password"]')].every(input => !input.value),
    cardText: card?.innerText || '',
  }
})
const finalProxy = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
if (!finalState.done || !finalState.supplementHidden || !finalState.dialogClosed || !finalState.passwordsEmpty
  || finalProxy.executeRequests !== 2 || finalProxy.committedResponsesReset !== 1 || !finalProxy.executeRequestIdsMatch) {
  throw new Error(`Final live RST recovery state mismatch: ${JSON.stringify({ finalState, finalProxy })}`)
}
const finalScreenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-live-rst-executed-2026-12-14.png' })
console.log({ taskSpaceId: task.spaceId, firstAttempt, uncertain, uncertainScreenshot, held, pending, release,
  finalState, finalProxy, finalScreenshot })
