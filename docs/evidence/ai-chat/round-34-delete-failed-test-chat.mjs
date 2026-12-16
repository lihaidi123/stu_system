const space = await taskSpace(1);
const page = space.page("p1");
const before = await page.evaluate(() => [...document.querySelectorAll('.assistant-session-row')].map((row, index) => ({ index, selected: row.classList.contains('selected'), title: row.querySelector('strong')?.textContent })));
if (before.length !== 3 || !before[0]?.selected || before.slice(1).some(row => row.selected)) {
  throw new Error("Conversation list changed; refusing to delete unexpected sessions");
}
await page.click('.assistant-session-row:nth-child(3) button[aria-label="删除会话"]', { label: "Delete failed test chat" });
await page.waitForFunction(() => document.querySelectorAll('.assistant-session-row').length === 2, undefined, { timeout: 10000 });
await page.click('.assistant-session-row:nth-child(2) button[aria-label="删除会话"]', { label: "Delete failed test chat" });
await page.waitForFunction(() => document.querySelectorAll('.assistant-session-row').length === 1, undefined, { timeout: 10000 });
console.log({ remaining: await page.evaluate(() => [...document.querySelectorAll('.assistant-session-row')].map(row => ({ selected: row.classList.contains('selected'), title: row.querySelector('strong')?.textContent }))) });
