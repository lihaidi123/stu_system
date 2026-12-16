const space = await taskSpace(1);
const page = space.page("p1");
await page.click('button[aria-label="账户头像菜单"]', { label: "Close account menu" });
console.log(await page.snapshot());
