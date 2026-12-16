const space = await taskSpace(1);
const page = space.page("p1");
console.log(await page.evaluate(() => [...document.querySelectorAll('.assistant-session-row')].map((row, index) => ({
  index,
  selected: row.classList.contains('selected'),
  title: row.querySelector('strong')?.textContent,
  buttonCount: row.querySelectorAll('button').length,
  hasDelete: Boolean(row.querySelector('button[aria-label="删除会话"]')),
}))));
