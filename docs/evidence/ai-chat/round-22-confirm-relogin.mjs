const space = await takeOverTaskSpace(1);
const pages = await space.pages();
const tabs = await space.tabs();
let page = pages[0];
if (!page) {
  const tab = tabs.find(item => item.active) ?? tabs[0];
  if (!tab) throw new Error("No browser page remains in task space 1");
  page = tab.page.label ? tab.page : await space.adopt(tab.page);
}
console.log({ url: await page.url(), snapshot: await page.snapshot() });
