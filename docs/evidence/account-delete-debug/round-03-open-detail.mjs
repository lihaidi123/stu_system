const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
await page.click('css=button:has-text("详情 / 编辑") >> nth=0', { label: '打开首个账户详情' })
await page.waitForSelector('text=账户详情与维护', { timeout: 10000 })
await page.waitForTimeout(500)
console.log(await page.snapshot())
