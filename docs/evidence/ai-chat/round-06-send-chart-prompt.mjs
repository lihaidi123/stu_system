const space = await taskSpace(1);
const page = space.page("p1");
await page.click('button[aria-label="隐藏会话"]', { label: "Hide session sidebar" });
const toggleInfo = await page.evaluate(() => {
  const sw = document.querySelector('[role="switch"]');
  const core = document.querySelector('.el-switch__core');
  return sw ? { checked: sw.getAttribute('aria-checked'), label: sw.getAttribute('aria-label'), text: sw.textContent, coreBox: core?.getBoundingClientRect().toJSON() } : null;
});
if (!toggleInfo) throw new Error("Chart switch was not present");
if (toggleInfo.checked !== "true") await page.click('.el-switch__core', { label: "Enable chart generation" });
const before = await page.evaluate(() => [...document.querySelectorAll('[role="switch"]')].map(node => ({ checked: node.getAttribute('aria-checked'), label: node.getAttribute('aria-label') })));
await page.fill('textarea[aria-label="消息内容"]', "请根据我当前授权范围的可见成绩，生成一张最适合展示整体成绩数据的图表；如果可见数据不足，请在回答中说明原因。");
await page.click('button[aria-label="发送"]', { label: "Send chart request" });
await page.waitForFunction(() => document.querySelectorAll('.assistant-message').length >= 3, { timeout: 90000 });
console.log({ chartSwitch: before, snapshot: await page.snapshot() });
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
