const space = await takeOverTaskSpace(1);
const page = space.userPage();
if (!page.label) await space.adopt(page);
console.log({ url: await page.url(), snapshot: await page.snapshot() });
