const SPACE_ID = 13
const entry = (await listTaskSpaces()).find(s => s.id === SPACE_ID)
const task = entry.ownership === 'user' ? await claimTaskSpace(SPACE_ID) : await taskSpace(SPACE_ID)
const page = (await task.pages())[0] ?? await task.adopt((await task.tabs())[0].page)
await page.waitForSelector('text=账户目录', { timeout: 15000 })
await page.click('css=button:has-text("详情 / 编辑") >> nth=0', { label: '打开首个账户详情' })
await page.waitForSelector('text=账户详情与维护', { timeout: 10000 })
console.log({ taskSpaceId: task.spaceId, page: page.label })
console.log(await page.snapshot())
