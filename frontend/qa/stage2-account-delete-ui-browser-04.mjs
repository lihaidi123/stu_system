const task = await taskSpace(11)
const page = task.page('p2')
await page.fill('textarea[aria-label="消息内容"]', '请删除账户 Synthetic Teacher')
await page.click('button[aria-label="发送"]')
await page.waitForTimeout(3500)
console.log({
  state: await page.evaluate(() => ({ body: document.body.innerText, drafts: [...document.querySelectorAll('.assistant-write-draft-card')].map(el => el.innerText) })),
  snapshot: await page.snapshot({ scope: 'full_page' }),
})
