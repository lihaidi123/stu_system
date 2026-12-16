const task = await taskSpace(1)
const page = task.page('p1')
const metrics = await page.evaluate(() => ({
  viewport: { width: innerWidth, height: innerHeight },
  document: { width: document.documentElement.scrollWidth, height: document.documentElement.scrollHeight },
  assistantScroll: [...document.querySelectorAll('.assistant-messages')].map(node => ({
    clientHeight: node.clientHeight, scrollHeight: node.scrollHeight, scrollTop: node.scrollTop,
  })),
  pendingFields: [...document.querySelectorAll('.assistant-draft-input-field span')].map(node => node.textContent),
  actionButtons: [...document.querySelectorAll('.assistant-write-draft-card button')].map(node => ({text: node.innerText, disabled: node.disabled})),
}))
await page.evaluate(() => document.querySelector('.assistant-messages')?.scrollTo(0, 0))
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/ai-write/admin-drafts-incomplete-viewport.png' })
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/ai-write/admin-drafts-incomplete-full.png', fullPage: true })
console.log({ taskSpaceId: task.spaceId, metrics })
