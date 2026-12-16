const task = await taskSpace("Real AI chart toggle validation");
const page = task.page("p1");
await page.goto("http://127.0.0.1:5173/");
await page.waitForLoadState();
console.log({ taskSpaceId: task.spaceId, page: page.label, url: await page.url(), title: await page.title() });
console.log(await page.snapshot());
