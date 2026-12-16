const SPACE_ID = 13
const entry = (await listTaskSpaces()).find(s => s.id === SPACE_ID)
const task = entry.ownership === 'user' ? await claimTaskSpace(SPACE_ID) : await taskSpace(SPACE_ID)
const page = task.page('p2')
console.log({ url: await page.url(), title: await page.title() })
console.log(await page.snapshot())
