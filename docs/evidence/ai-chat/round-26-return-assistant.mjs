const space = await taskSpace(1);
const page = space.page("p1");
await page.evaluate(() => {
  const button = [...document.querySelectorAll('button')].find(node => node.textContent?.trim() === 'AI 助手');
  if (!button) throw new Error('AI Assistant navigation button was not found');
  button.click();
});
await page.waitForFunction(() => document.querySelector('.assistant-layout'), undefined, { timeout: 10000 });
console.log(await page.snapshot());
