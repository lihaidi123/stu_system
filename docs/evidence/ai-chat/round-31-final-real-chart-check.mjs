const space = await taskSpace(1);
const page = space.page("p1");
await page.click('button[aria-label="新建会话"]', { label: "Create final validation chat" });
await page.waitForTimeout(500);
const checked = await page.evaluate(() => document.querySelector('.el-switch__input')?.checked);
if (!checked) await page.click('.el-switch__core', { label: "Enable chart generation" });
if (!await page.evaluate(() => document.querySelector('.el-switch__input')?.checked)) throw new Error("Chart switch did not enable");
const previous = await page.evaluate(() => document.querySelectorAll('.assistant-message').length);
await page.fill('textarea[aria-label="消息内容"]', "请绘制成绩分布图。");
await page.click('button[aria-label="发送"]', { label: "Send final real chart request" });
await page.waitForFunction((count) => {
  const added = [...document.querySelectorAll('.assistant-message')].slice(count);
  return added.some(node => node.classList.contains('is-chart'))
    || added.some(node => node.classList.contains('from-assistant') && !node.classList.contains('is-thinking')
      && /数据不足|不支持|无法生成图表|安全完成数据查询/.test(node.innerText || ''));
}, previous, { timeout: 90000, polling: 400 });
await page.waitForTimeout(800);
const result = await page.evaluate((count) => ({
  added: [...document.querySelectorAll('.assistant-message')].slice(count).map(node => ({
    role: node.classList.contains('is-chart') ? 'CHART' : node.classList.contains('from-assistant') ? 'ASSISTANT' : 'USER',
    text: node.innerText?.slice(0, 600),
  })),
  chartTitle: document.querySelector('.assistant-chart-heading h3')?.textContent,
  tableRows: [...document.querySelectorAll('.assistant-chart-table tbody tr')].map(row => row.innerText),
  canvas: Boolean(document.querySelector('.assistant-chart-canvas canvas')),
  switchEnabled: document.querySelector('.el-switch__input')?.checked,
}), previous);
await page.evaluate(() => { const n=document.querySelector('.assistant-messages'); if(n)n.scrollTop=n.scrollHeight; });
await page.waitForTimeout(350);
console.log(result);
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
