const task = await taskSpace(15)
const page = task.page('p2')
const proxyReset = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
if (proxyReset.executeRequests !== 0 || proxyReset.committedResponsesReset !== 0) {
  throw new Error(`The dedicated TCP proxy was not reset before this case: ${JSON.stringify(proxyReset)}`)
}

await page.click('button[aria-label="新建会话"]')
await page.waitForTimeout(200)
await page.fill('textarea[aria-label="消息内容"]', '新建员工账户 Synthetic RST Teacher Second')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(() => [...document.querySelectorAll('.assistant-write-draft-card h3')]
  .some(item => item.innerText.includes('新增员工账户')), undefined, { timeout: 12000 })
const draft = await page.evaluate(() => {
  const card = [...document.querySelectorAll('.assistant-write-draft-card')]
    .find(item => item.querySelector('h3')?.innerText.includes('新增员工账户'))
  if (card) card.id = 'qa-live-account-create-rst-02'
  return { found: Boolean(card), card: card?.innerText || '' }
})
if (!draft.found) throw new Error('The second live ACCOUNT_CREATE draft is missing')
await page.fill('#qa-live-account-create-rst-02 input[aria-label="工号"]', 'SYN-LIVERST-COUNSELOR-03')
await page.fill('#qa-live-account-create-rst-02 input[aria-label="登录用户名"]', 'synthetic-liverst-counselor-03')
await page.click('#qa-live-account-create-rst-02 button')
await page.waitForFunction(() => !document.querySelector('#qa-live-account-create-rst-02 input[aria-label="工号"]'), undefined, { timeout: 6000 })
await page.click('#qa-live-account-create-rst-02 button')
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog input[aria-label="当前账户密码"]'), undefined, { timeout: 5000 })
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticAdmin!234')
await page.fill('input[aria-label="新账户临时密码"]', 'NewCounselor!234')
await page.click('.assistant-write-confirm-dialog button.el-button--primary')

let proxyState = null
for (let attempt = 0; attempt < 80; attempt++) {
  proxyState = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
  if (proxyState.committedResponsesReset === 1) break
  await new Promise(resolve => setTimeout(resolve, 150))
}
if (proxyState?.executeRequests !== 1 || proxyState.committedResponsesReset !== 1) {
  throw new Error(`The TCP proxy did not observe and reset the committed first execute: ${JSON.stringify(proxyState)}`)
}
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog [role="alert"]'), undefined, { timeout: 8000 })
const uncertainState = await page.evaluate(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  return {
    dialogOpen: Boolean(dialog),
    alert: dialog?.querySelector('[role="alert"]')?.innerText || '',
    retryReminder: dialog?.innerText.includes('重试会复用原确认和请求标识') || false,
    temporaryPasswordReminder: dialog?.innerText.includes('请重新输入临时密码') || false,
    passwordInputsEmpty: [...(dialog?.querySelectorAll('input[type="password"]') || [])].every(input => !input.value),
    retryDisabled: dialog?.querySelector('button.el-button--primary')?.disabled,
  }
})
if (!uncertainState.dialogOpen || !uncertainState.retryReminder || !uncertainState.temporaryPasswordReminder
  || !uncertainState.passwordInputsEmpty || !uncertainState.retryDisabled) {
  throw new Error(`Live Vue retry state after backend commit/RST was unexpected: ${JSON.stringify(uncertainState)}`)
}
const screenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-live-rst-uncertain-2026-12-14.png' })
console.log({ taskSpaceId: task.spaceId, proxyState, uncertainState, screenshot })
