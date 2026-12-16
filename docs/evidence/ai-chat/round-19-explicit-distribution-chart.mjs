const space = await taskSpace(1);
const page = space.page("p1");
const initial = await page.evaluate(() => ({
  enabled: document.querySelector('.el-switch__input')?.checked,
  messages: document.querySelectorAll('.assistant-message').length,
}));
if (!initial.enabled) {
  await page.click('.el-switch__core', { label: "Enable chart generation" });
}
await page.fill('textarea[aria-label="消息内容"]', "请生成一张按学期分组的成绩分布图。");
await page.click('button[aria-label="发送"]', { label: "Send explicit distribution request" });
await page.waitForFunction(() => {
  const messages = [...document.querySelectorAll('.assistant-message')];
  return messages.some(node => node.classList.contains('is-chart'))
    || messages.some(node => node.classList.contains('from-assistant')
      && !node.classList.contains('is-thinking')
      && /当前授权范围内的数据不足|当前不支持|暂时无法判断|无法生成图表/.test(node.innerText || ''));
}, undefined, { timeout: 90000, polling: 500 });
const result = await page.evaluate(() => ({
  messages: [...document.querySelectorAll('.assistant-message')].map(node => ({
    role: node.classList.contains('is-chart') ? 'CHART' : node.classList.contains('from-assistant') ? 'ASSISTANT' : 'USER',
    text: node.innerText?.slice(0, 700),
  })),
  chartTitle: document.querySelector('.assistant-chart-heading h3')?.textContent,
  chartRows: [...document.querySelectorAll('.assistant-chart-table tbody tr')].map(row => row.innerText),
  chartCanvas: Boolean(document.querySelector('.assistant-chart-canvas canvas')),
  errors: [...document.querySelectorAll('[role="alert"]')].map(node => node.textContent),
}));
console.log(result);
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
