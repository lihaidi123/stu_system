const task = await taskSpace(1)
const page = task.page('p1')
await page.reload({ waitUntil: 'domcontentloaded' })
await page.waitForTimeout(900)
if (!await page.evaluate(() => Boolean(document.querySelector('.assistant-messages')))) {
  await page.click('button.new-nav-item:nth-child(6)')
  await page.waitForTimeout(450)
}
await page.evaluate(() => document.querySelector('.assistant-messages')?.scrollTo(0, 280))
await page.waitForTimeout(120)
const beforeSave = await page.evaluate(() => ({
  permission: document.querySelector('.assistant-permission')?.getBoundingClientRect().toJSON(),
  field: document.querySelector('input[aria-label="学生学号"]')?.getBoundingClientRect().toJSON(),
  hit: document.elementFromPoint(650, 390)?.getAttribute('aria-label') || document.elementFromPoint(650, 390)?.innerText?.slice(0,30),
}))
await page.fill('input[aria-label="学生学号"]', 'SYNTH-44')
await page.click('.assistant-messages article:nth-of-type(1) .assistant-draft-inputs button', { label: 'Save synthetic student number' })
await page.waitForTimeout(180)
await page.evaluate(() => document.querySelector('.assistant-messages')?.scrollTo(0, 0))
await page.click('.assistant-messages article:nth-of-type(1) button', { label: 'Review completed student draft' })
await page.waitForTimeout(180)
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/ai-write/student-confirmation-dialog.png' })
console.log({ taskSpaceId: task.spaceId, beforeSave, dialog: await page.snapshot({ scope: 'full_page' }) })
