const task = await taskSpace(15)
const page = task.page('p2')
const cardExists = await page.evaluate(() => {
  const card = [...document.querySelectorAll('.assistant-write-draft-card')]
    .find(item => item.querySelector('h3')?.innerText.includes('新增员工账户'))
  if (card) card.id = 'qa-live-account-create-draft'
  return Boolean(card)
})
if (!cardExists) throw new Error('The real API did not prepare an ACCOUNT_CREATE draft')

await page.fill('#qa-live-account-create-draft input[aria-label="工号"]', 'SYN-LIVERST-COUNSELOR-01')
await page.fill('#qa-live-account-create-draft input[aria-label="登录用户名"]', 'synthetic-liverst-counselor')
await page.click('#qa-live-account-create-draft button')
await page.waitForFunction(() => !document.querySelector('#qa-live-account-create-draft input[aria-label="工号"]')
  && document.querySelector('#qa-live-account-create-draft')?.innerText.includes('SYN-LIVERST-COUNSELOR-01'), undefined, { timeout: 8000 })
await page.click('#qa-live-account-create-draft button')
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog input[aria-label="当前账户密码"]'), undefined, { timeout: 5000 })
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticAdmin!234')
await page.fill('input[aria-label="新账户临时密码"]', 'NewCounselor!234')
await page.click('.assistant-write-confirm-dialog button.el-button--primary')

let proxyState = null
for (let attempt = 0; attempt < 60; attempt++) {
  proxyState = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
  if (proxyState.committedResponsesReset === 1) break
  await new Promise(resolve => setTimeout(resolve, 200))
}
if (proxyState?.committedResponsesReset !== 1 || proxyState.executeRequests !== 1) {
  throw new Error(`The live API response was not reset after commit: ${JSON.stringify(proxyState)}`)
}
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog [role="alert"]'), undefined, { timeout: 8000 })
const resetState = await page.evaluate(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  return {
    dialogOpen: Boolean(dialog),
    message: dialog?.querySelector('[role="alert"]')?.innerText || '',
    retryReminder: dialog?.innerText.includes('重试会复用原确认和请求标识') || false,
    passwordInputsEmpty: [...(dialog?.querySelectorAll('input[type="password"]') || [])].every(input => !input.value),
    retryButtonDisabled: dialog?.querySelector('button.el-button--primary')?.disabled,
  }
})
if (!resetState.dialogOpen || !resetState.retryReminder || !resetState.passwordInputsEmpty || !resetState.retryButtonDisabled) {
  throw new Error(`Unexpected live RST recovery state: ${JSON.stringify({ resetState, proxyState })}`)
}
const screenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-live-rst-uncertain-2026-12-14.png' })
console.log({ taskSpaceId: task.spaceId, proxyState, resetState, screenshot })
