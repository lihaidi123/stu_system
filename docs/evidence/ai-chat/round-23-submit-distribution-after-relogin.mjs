const space = await taskSpace(1);
const page = space.page("p1");
const enabledBefore = await page.evaluate(() => document.querySelector('.el-switch__input')?.checked);
if (!enabledBefore) await page.click('.el-switch__core', { label: "Enable chart generation" });
const enabled = await page.evaluate(() => document.querySelector('.el-switch__input')?.checked);
if (!enabled) throw new Error("Chart switch is not enabled");
const previousMessages = await page.evaluate(() => document.querySelectorAll('.assistant-message').length);
await page.fill('textarea[aria-label="消息内容"]', "请生成一张按学期分组的成绩分布图。");
await page.click('button[aria-label="发送"]', { label: "Send distribution chart request" });
await page.waitForFunction((previous) => {
  const messages = [...document.querySelectorAll('.assistant-message')];
  const added = messages.slice(previous);
  return added.some(node => node.classList.contains('is-chart'))
    || added.some(node => node.classList.contains('from-assistant')
      && !node.classList.contains('is-thinking')
      && /当前授权范围内的数据不足|当前不支持|暂时无法判断|无法生成图表|本次未能安全/.test(node.innerText || ''));
}, previousMessages, { timeout: 90000, polling: 500 });
const result = await page.evaluate((previous) => {
  const messages = [...document.querySelectorAll('.assistant-message')];
  return {
    addedMessages: messages.slice(previous).map(node => ({
      role: node.classList.contains('is-chart') ? 'CHART' : node.classList.contains('from-assistant') ? 'ASSISTANT' : 'USER',
      text: node.innerText?.slice(0, 900),
    })),
    chartTitle: document.querySelector('.assistant-chart-heading h3')?.textContent,
    chartRows: [...document.querySelectorAll('.assistant-chart-table tbody tr')].map(row => row.innerText),
    chartCanvas: Boolean(document.querySelector('.assistant-chart-canvas canvas')),
    errors: [...document.querySelectorAll('[role="alert"]')].map(node => node.textContent),
  };
}, previousMessages);
console.log(result);
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
