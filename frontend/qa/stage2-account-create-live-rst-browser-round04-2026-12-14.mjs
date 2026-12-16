const task = await taskSpace(15)
const page = task.page('p2')
if (!await page.evaluate(() => Boolean(document.querySelector('.assistant-write-confirm-dialog')))) {
  throw new Error('The real ACCOUNT_CREATE confirmation dialog is no longer open')
}
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticAdmin!234')
await page.fill('input[aria-label="新账户临时密码"]', 'NewCounselor!234')
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
let proxyState = null
for (let attempt = 0; attempt < 60; attempt++) {
  proxyState = await (await fetch('http://127.0.0.1:8192/__qa/state')).json()
  if (proxyState.committedResponsesReset === 1 || proxyState.executeRequests > 0) break
  await new Promise(resolve => setTimeout(resolve, 200))
}
await page.waitForTimeout(250)
const state = await page.evaluate(() => ({
  dialogOpen: Boolean(document.querySelector('.assistant-write-confirm-dialog')),
  error: document.querySelector('.assistant-write-confirm-dialog [role="alert"]')?.innerText || '',
  text: document.querySelector('.assistant-write-confirm-dialog')?.innerText || '',
  passwordInputsEmpty: [...document.querySelectorAll('.assistant-write-confirm-dialog input[type="password"]')].every(input => !input.value),
}))
if (proxyState?.committedResponsesReset !== 1 || proxyState.executeRequests !== 1) {
  throw new Error(`First live execute did not commit and reset its response: ${JSON.stringify({ proxyState, state })}`)
}
if (!state.dialogOpen || !state.text.includes('重试会复用原确认和请求标识') || !state.passwordInputsEmpty) {
  throw new Error(`Unexpected live TCP-loss UI state: ${JSON.stringify({ proxyState, state })}`)
}
const screenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-live-rst-uncertain-2026-12-14.png' })
console.log({ taskSpaceId: task.spaceId, proxyState, state, screenshot })
