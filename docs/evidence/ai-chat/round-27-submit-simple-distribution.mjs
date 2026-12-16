const space = await taskSpace(1);
const page = space.page("p1");
await page.click('button[aria-label="新建会话"]', { label: "Create verification conversation" });
await page.waitForTimeout(700);
const before = await page.evaluate(() => ({
  messages: document.querySelectorAll('.assistant-message').length,
  checked: document.querySelector('.el-switch__input')?.checked,
}));
if (before.messages !== 0) throw new Error("A fresh verification conversation was not opened");
if (!before.checked) await page.click('.el-switch__core', { label: "Enable chart generation" });
if (!await page.evaluate(() => document.querySelector('.el-switch__input')?.checked)) throw new Error("Chart switch is not enabled");
await page.fill('textarea[aria-label="消息内容"]', "请绘制成绩分布图。");
const oldCount = await page.evaluate(() => document.querySelectorAll('.assistant-message').length);
await page.click('button[aria-label="发送"]', { label: "Send distribution chart" });
await page.waitForFunction((n) => {
  const nodes = [...document.querySelectorAll('.assistant-message')].slice(n);
  return nodes.some(node => node.classList.contains('is-chart'))
    || nodes.some(node => node.classList.contains('from-assistant') && !node.classList.contains('is-thinking')
      && /数据不足|不支持|无法生成图表|安全完成数据查询/.test(node.innerText || ''));
}, oldCount, { timeout: 90000, polling: 400 });
await page.waitForTimeout(1200);
const result = await page.evaluate((n) => ({
  enabled: document.querySelector('.el-switch__input')?.checked,
  messages: [...document.querySelectorAll('.assistant-message')].slice(n).map(node => ({
    role: node.classList.contains('is-chart') ? 'CHART' : node.classList.contains('from-assistant') ? 'ASSISTANT' : 'USER',
    text: node.innerText?.slice(0, 900),
  })),
  chartTitle: document.querySelector('.assistant-chart-heading h3')?.textContent,
  chartRows: [...document.querySelectorAll('.assistant-chart-table tbody tr')].map(row => row.innerText),
  chartCanvas: Boolean(document.querySelector('.assistant-chart-canvas canvas')),
  error: document.querySelector('.assistant-message-error')?.textContent,
}), oldCount);
console.log(result);
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
