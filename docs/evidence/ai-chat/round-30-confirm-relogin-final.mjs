const task = await takeOverTaskSpace(1);
const pages = await task.pages();
const tabs = await task.tabs();
const page = pages[0] ?? (tabs[0]?.page.label ? tabs[0].page : await task.adopt(tabs[0].page));
console.log({ taskSpaceId: task.spaceId, url: await page.url(), snapshot: await page.snapshot() });
