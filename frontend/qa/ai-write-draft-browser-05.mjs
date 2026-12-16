const task = await taskSpace(1)
const page = task.page('p1')
await page.evaluate(() => {
  const node = document.querySelector('.assistant-messages')
  if (node) node.scrollTop = node.scrollHeight
})
await page.waitForTimeout(250)
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/ai-write/admin-drafts-fields-viewport.png' })
console.log(await page.snapshot({ scope: 'full_page' }))
