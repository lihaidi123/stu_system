const space = await taskSpace(1);
const page = space.page("p1");
await page.evaluate(() => { const n=document.querySelector('.assistant-messages'); if(n)n.scrollTop=0; });
await page.waitForTimeout(300);
console.log(await page.snapshot());
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/real-chart-answer-2026-11-30.png" });
