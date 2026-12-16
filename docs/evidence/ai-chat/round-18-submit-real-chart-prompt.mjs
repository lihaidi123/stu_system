const space = await taskSpace(1);
const page = space.page("p1");
const before = await page.evaluate(() => ({
  messages: document.querySelectorAll('.assistant-message').length,
  checked: document.querySelector('.el-switch__input')?.checked,
}));
if (before.messages !== 0) throw new Error("Expected a fresh conversation before real chart request");
if (!before.checked) await page.click(".el-switch__core", { label: "Enable chart generation" });
const enabled = await page.evaluate(() => document.querySelector('.el-switch__input')?.checked);
if (!enabled) throw new Error("Chart switch is not enabled");
await page.fill('textarea[aria-label="消息内容"]', "请根据我当前授权范围的可见成绩，生成一张最适合展示整体成绩数据的图表；如果可见数据不足，请在回答中说明原因。");
await page.click('button[aria-label="发送"]', { label: "Send real chart request" });
await page.waitForFunction(() => {
  const messages = [...document.querySelectorAll('.assistant-message')];
  const hasChart = messages.some(node => node.classList.contains('is-chart'));
  const finishedWithoutChart = messages.some(node => node.classList.contains('from-assistant')
    && !node.classList.contains('is-thinking')
    && /数据不足|不支持所请求|暂时无法判断|无法生成图表/.test(node.innerText || ''));
  return hasChart || finishedWithoutChart;
}, undefined, { timeout: 90000, polling: 500 });
const result = await page.evaluate(() => ({
  roles: [...document.querySelectorAll('.assistant-message')].map(node => ({
    role: node.classList.contains('is-chart') ? 'CHART' : node.classList.contains('from-assistant') ? 'ASSISTANT' : 'USER',
    text: node.innerText?.slice(0, 500),
    status: node.classList.contains('is-thinking') ? 'RUNNING' : 'DONE',
  })),
  chartTitle: document.querySelector('.assistant-chart-heading h3')?.textContent,
  chartTableRows: document.querySelectorAll('.assistant-chart-table tbody tr').length,
  error: document.querySelector('.assistant-message-error')?.textContent,
  checked: document.querySelector('.el-switch__input')?.checked,
}));
console.log(result);
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
