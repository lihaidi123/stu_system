const space = await taskSpace(1);
const page = space.page("p1");
console.log({ url: await page.url(), info: await page.info() });
console.log(await page.snapshot());
