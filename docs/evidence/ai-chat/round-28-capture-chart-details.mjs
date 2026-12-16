const space = await taskSpace(1);
const page = space.page("p1");
await page.evaluate(() => {
  const messages = document.querySelector('.assistant-messages');
  if (messages) messages.scrollTop = messages.scrollHeight;
});
await page.waitForTimeout(500);
const result = await page.evaluate(() => ({
  chartTitle: document.querySelector('.assistant-chart-heading h3')?.textContent,
  chartRows: [...document.querySelectorAll('.assistant-chart-table tbody tr')].map(row => row.innerText),
  chartCanvas: Boolean(document.querySelector('.assistant-chart-canvas canvas')),
  messages: [...document.querySelectorAll('.assistant-message')].slice(-4).map(node => ({
    role: node.classList.contains('is-chart') ? 'CHART' : node.classList.contains('from-assistant') ? 'ASSISTANT' : 'USER',
    text: node.innerText?.slice(0, 900),
  })),
}));
console.log(result);
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
