const space = await taskSpace(1);
const page = space.page("p1");
await page.waitForFunction(() => {
  const messages = [...document.querySelectorAll('.assistant-message')];
  let lastUser = -1;
  messages.forEach((node, index) => { if (node.classList.contains('from-user')) lastUser = index; });
  const result = messages.slice(lastUser + 1);
  return result.some(node => node.classList.contains('is-chart'))
    || result.some(node => node.classList.contains('from-assistant')
      && !node.classList.contains('is-thinking') && !/正在思考/.test(node.innerText || ''));
}, undefined, { timeout: 90000, polling: 500 });
const result = await page.evaluate(() => {
  const messages = [...document.querySelectorAll('.assistant-message')];
  let lastUser = -1;
  messages.forEach((node, index) => { if (node.classList.contains('from-user')) lastUser = index; });
  return {
    resultMessages: messages.slice(lastUser + 1).map(node => ({
      role: node.classList.contains('is-chart') ? 'CHART' : node.classList.contains('from-assistant') ? 'ASSISTANT' : 'OTHER',
      text: node.innerText?.slice(0, 800),
    })),
    chartTitle: document.querySelector('.assistant-chart-heading h3')?.textContent,
    chartRows: [...document.querySelectorAll('.assistant-chart-table tbody tr')].map(row => row.innerText),
    chartCanvas: Boolean(document.querySelector('.assistant-chart-canvas canvas')),
    error: document.querySelector('.assistant-message-error')?.textContent,
  };
});
console.log(result);
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
