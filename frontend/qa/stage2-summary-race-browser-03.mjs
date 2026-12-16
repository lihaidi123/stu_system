const task = await taskSpace(5)
const page = task.page('p1')
await page.click('input[aria-label="按学期筛选概览"]')
console.log({ taskSpaceId: task.spaceId, snapshot: await page.snapshot() })
