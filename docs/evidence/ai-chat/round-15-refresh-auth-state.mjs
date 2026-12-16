const space = await taskSpace(1);
const page = space.page("p1");
await page.reload();
await page.waitForLoadState();
console.log(await page.snapshot());
