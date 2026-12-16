const task = await taskSpace(15)
const page = task.page('p2')
await page.click('nav button:nth-child(6)')
await page.waitForFunction(() => document.querySelector('textarea[aria-label="消息内容"]'), undefined, { timeout: 8000 })
await page.fill('textarea[aria-label="消息内容"]', '新建员工账户 Synthetic RST Teacher')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(() => [...document.querySelectorAll('.assistant-write-draft-card h3')]
  .some(item => item.innerText.includes('新增员工账户')), undefined, { timeout: 15000 })
console.log({ taskSpaceId: task.spaceId, snapshot: await page.snapshot({ scope: 'full_page' }) })
