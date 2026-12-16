const space = await taskSpace(1);
const page = space.page("p1");
await page.press("body", "Escape");
console.log(await page.snapshot());
