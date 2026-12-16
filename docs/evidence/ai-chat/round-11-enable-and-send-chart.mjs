const space = await taskSpace(1);
const page = space.page("p1");
const state = await page.evaluate(() => ({
  switchText: document.querySelector('.el-switch__core')?.textContent?.trim(),
  checked: document.querySelector('.el-switch__input')?.checked,
}));
if (!state.checked) await page.click(".el-switch__core", { label: "Enable chart generation" });
const enabled = await page.evaluate(() => document.querySelector('.el-switch__input')?.checked);
if (!enabled) throw new Error("Chart switch did not enable");
await page.fill('textarea[aria-label="消息内容"]', "请根据我当前授权范围的可见成绩，生成一张最适合展示整体成绩数据的图表；如果可见数据不足，请在回答中说明原因。");
await page.click('button[aria-label="发送"]', { label: "Send chart request" });
await page.waitForFunction(() => {
  const messages = [...document.querySelectorAll('.assistant-message')];
  return messages.some(node => node.classList.contains('is-chart'))
    || messages.some(node => /数据不足|不支持所请求|暂时无法判断/.test(node.innerText || '') && !node.classList.contains('is-thinking'));
}, undefined, { timeout: 90000 });
console.log({ chartEnabled: enabled, url: await page.url(), snapshot: await page.snapshot() });
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-chat-2026-11-30.png" });
