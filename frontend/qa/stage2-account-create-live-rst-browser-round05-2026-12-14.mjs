const task = await taskSpace(15)
const page = task.page('p2')
if (await page.evaluate(() => Boolean(document.querySelector('.assistant-write-confirm-dialog')))) {
  await page.click('.assistant-write-confirm-dialog button[aria-label="关闭确认窗口"]')
}
await page.click('button[aria-label="新建会话"]')
await page.waitForTimeout(250)
await page.fill('textarea[aria-label="消息内容"]', '新建员工账户 Synthetic RST Teacher Fresh')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(() => [...document.querySelectorAll('.assistant-write-draft-card h3')]
  .some(item => item.innerText.includes('新增员工账户')), undefined, { timeout: 12000 })
const cardFound = await page.evaluate(() => {
  const card = [...document.querySelectorAll('.assistant-write-draft-card')]
    .find(item => item.querySelector('h3')?.innerText.includes('新增员工账户'))
  if (card) card.id = 'qa-live-account-create-fresh'
  return Boolean(card)
})
if (!cardFound) throw new Error('Fresh live ACCOUNT_CREATE draft is not present')
await page.fill('#qa-live-account-create-fresh input[aria-label="工号"]', 'SYN-LIVERST-COUNSELOR-02')
await page.fill('#qa-live-account-create-fresh input[aria-label="登录用户名"]', 'synthetic-liverst-counselor-02')
await page.click('#qa-live-account-create-fresh button')
await page.waitForFunction(() => !document.querySelector('#qa-live-account-create-fresh input[aria-label="工号"]'), undefined, { timeout: 6000 })
await page.click('#qa-live-account-create-fresh button')
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog input[aria-label="当前账户密码"]'), undefined, { timeout: 5000 })
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticAdmin!234')
await page.fill('input[aria-label="新账户临时密码"]', 'NewCounselor!234')
await page.click('.assistant-write-confirm-dialog button.el-button--primary')

let resetProxyState = null
for (let attempt = 0; attempt < 60; attempt++) {
  resetProxyState = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
  if (resetProxyState.committedResponsesReset === 1 || resetProxyState.executeRequests > 0) break
  await new Promise(resolve => setTimeout(resolve, 150))
}
await page.waitForTimeout(200)
const uncertainState = await page.evaluate(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  return {
    dialogOpen: Boolean(dialog),
    error: dialog?.querySelector('[role="alert"]')?.innerText || '',
    retryReminder: dialog?.innerText.includes('重试会复用原确认和请求标识') || false,
    needsTemporaryPasswordAgain: dialog?.innerText.includes('请重新输入临时密码') || false,
    passwordInputsEmpty: [...(dialog?.querySelectorAll('input[type="password"]') || [])].every(input => !input.value),
    retryButtonDisabled: dialog?.querySelector('button.el-button--primary')?.disabled,
  }
})
if (resetProxyState?.committedResponsesReset !== 1 || resetProxyState.executeRequests !== 1) {
  throw new Error(`First live execute did not commit and reset its response: ${JSON.stringify({ resetProxyState, uncertainState })}`)
}
if (!uncertainState.dialogOpen || !uncertainState.retryReminder || !uncertainState.needsTemporaryPasswordAgain
  || !uncertainState.passwordInputsEmpty || !uncertainState.retryButtonDisabled) {
  throw new Error(`Unexpected live TCP-loss UI state: ${JSON.stringify({ resetProxyState, uncertainState })}`)
}
const screenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-live-rst-uncertain-2026-12-14.png' })
console.log({ taskSpaceId: task.spaceId, resetProxyState, uncertainState, screenshot })
