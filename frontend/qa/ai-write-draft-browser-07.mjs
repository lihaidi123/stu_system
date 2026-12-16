const task = await taskSpace(1)
const page = task.page('p1')
await page.fill('input[aria-label="学生学号"]', 'SYNTH-44')
await page.click('.assistant-messages article:nth-of-type(1) .assistant-draft-inputs button', { label: 'Save synthetic student number' })
await page.waitForTimeout(200)
await page.evaluate(() => { const node = document.querySelector('.assistant-messages'); if (node) node.scrollTop = 0 })
await page.click('.assistant-messages article:nth-of-type(1) button', { label: 'Open student draft confirmation' })
await page.waitForTimeout(250)
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticCurrent!234')
await page.keyboard.press('Tab')
const fieldFocus = await page.evaluate(() => ({
  label: document.activeElement?.getAttribute('aria-label'),
  outline: getComputedStyle(document.activeElement).outlineStyle,
  borderColor: getComputedStyle(document.activeElement).borderColor,
}))
console.log({ taskSpaceId: task.spaceId, fieldFocus, snapshot: await page.snapshot({ scope: 'full_page' }) })
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/ai-write/student-confirmation-dialog.png' })
