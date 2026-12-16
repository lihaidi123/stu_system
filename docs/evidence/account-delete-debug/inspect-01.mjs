const SPACE_ID = 13
const entry = (await listTaskSpaces()).find(s => s.id === SPACE_ID)
const task = entry.ownership === 'user' ? await claimTaskSpace(SPACE_ID) : await taskSpace(SPACE_ID)
const page = (await task.pages())[0] ?? await task.adopt((await task.tabs())[0].page)
console.log({ url: await page.url(), title: await page.title(), pages: await task.pages().then(ps => ps.map(p => p.label)) })
console.log(await page.snapshot())
