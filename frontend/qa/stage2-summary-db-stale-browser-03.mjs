const task=await taskSpace(36)
const page=task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
const before=await fetch('http://127.0.0.1:18105/qa/state').then(r=>r.json())
await page.click('.overview-ai-summary-heading button.el-button--primary')
await page.waitForFunction(()=>document.querySelector('.overview-ai-summary [role="status"]')?.innerText.includes('正在整理当前范围的摘要'),undefined,{timeout:5000})
let providerState=null
for(let attempt=0;attempt<100;attempt++){
  providerState=await fetch('http://127.0.0.1:18105/qa/state').then(response=>response.json())
  if(providerState.summaryExplanationRequests>before.summaryExplanationRequests) break
  await new Promise(resolve=>setTimeout(resolve,50))
}
if(providerState.summaryExplanationRequests<=before.summaryExplanationRequests) throw new Error(`provider request not observed: ${JSON.stringify({before,providerState})}`)
console.log({taskSpaceId:task.spaceId,providerWaiting:providerState,metrics:await page.evaluate(()=>document.querySelector('.metrics-row')?.innerText)})
await page.waitForFunction(()=>document.querySelector('.metrics-row')?.innerText.includes('95')
  && document.querySelector('.overview-ai-summary-text')?.innerText.includes('当前范围内'),undefined,{timeout:30000})
const result=await page.evaluate(()=>({
  scope:document.querySelector('.overview-updated')?.innerText,
  metrics:document.querySelector('.metrics-row')?.innerText,
  explanation:document.querySelector('.overview-ai-summary-text')?.innerText,
  explanationError:document.querySelector('.overview-ai-summary-error')?.innerText||'',
}))
providerState=await fetch('http://127.0.0.1:18105/qa/state').then(response=>response.json())
if(!result.metrics.includes('95')||!result.explanation.includes('当前范围内')||providerState.summaryExplanationRequests<before.summaryExplanationRequests+2) throw new Error(JSON.stringify({result,providerState,before}))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/ai-summary/stage2-admin-db-stale-summary-recovered-2026-12-13.png'})
console.log({result,providerState,screenshot})
