const task = await taskSpace(1)
const page = task.page('p1')
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticCurrent!234')
await page.fill('input[aria-label="新账户临时密码"]', 'SyntheticTemp!234')
await page.keyboard.press('Tab')
const focus = await page.evaluate(() => ({
  label: document.activeElement?.getAttribute('aria-label'),
  outline: getComputedStyle(document.activeElement).outlineStyle,
  outlineWidth: getComputedStyle(document.activeElement).outlineWidth,
}))
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/ai-write/account-temporary-password-dialog.png' })
console.log({ taskSpaceId: task.spaceId, focus, snapshot: await page.snapshot({ scope: 'full_page' }) })
