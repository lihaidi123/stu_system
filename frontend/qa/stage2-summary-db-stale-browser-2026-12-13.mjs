import { createHmac, randomUUID } from 'node:crypto'

const task=await taskSpace('FULL-MATRIX stage2 summary real DB stale race 2026-12-13')
const page=await task.newPage()
const secret='synthetic-stage2-local-ui-secret-key-20261213'
const b64=value=>Buffer.from(JSON.stringify(value)).toString('base64url')
const now=Math.floor(Date.now()/1000)
const unsigned=`${b64({alg:'HS256',typ:'JWT'})}.${b64({sub:'1',username:'synthetic-admin',role:'ADMIN',version:0,jti:randomUUID(),iat:now,exp:now+3600})}`
const token=`${unsigned}.${createHmac('sha256',secret).update(unsigned).digest('base64url')}`
await page.goto('http://127.0.0.1:5217/')
await page.evaluate(value=>{
  localStorage.setItem('token',value)
  localStorage.setItem('user',JSON.stringify({id:1,username:'synthetic-admin',realName:'Synthetic Admin',role:'ADMIN'}))
  localStorage.setItem('ai-summary-enabled:1','false')
},token)
await page.reload({waitUntil:'domcontentloaded'})
await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await page.waitForFunction(()=>document.querySelector('.metrics-row')?.innerText.includes('80'),undefined,{timeout:15000})
await page.click('.overview-ai-disabled button')
await page.waitForFunction(()=>document.querySelector('[role="status"]')?.innerText.includes('正在整理当前范围的摘要'),undefined,{timeout:5000})

let providerState=null
for(let attempt=0;attempt<100;attempt++){
  providerState=await fetch('http://127.0.0.1:18105/qa/state').then(response=>response.json())
  if(providerState.summaryExplanationRequests>=1) break
  await new Promise(resolve=>setTimeout(resolve,50))
}
if(providerState?.summaryExplanationRequests<1) throw new Error(`provider request never entered: ${JSON.stringify(providerState)}`)
console.log({taskSpaceId:task.spaceId,providerWaiting:providerState,initialMetrics:await page.evaluate(()=>document.querySelector('.metrics-row')?.innerText)})

await page.waitForFunction(()=>document.querySelector('.overview-ai-summary-text')?.innerText.includes('当前范围内'),undefined,{timeout:30000})
const result=await page.evaluate(async()=>({
  scope:document.querySelector('.overview-updated')?.innerText,
  metrics:document.querySelector('.metrics-row')?.innerText,
  explanation:document.querySelector('.overview-ai-summary-text')?.innerText,
  explanationError:document.querySelector('.overview-ai-summary-error')?.innerText||'',
  provider:await fetch('http://127.0.0.1:18105/qa/state').then(r=>r.json()),
}))
if(!result.metrics.includes('95')||!result.explanation.includes('当前范围内')||result.provider.summaryExplanationRequests<2) throw new Error(JSON.stringify(result))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/ai-summary/stage2-admin-db-stale-summary-recovered-2026-12-13.png'})
console.log({result,screenshot})
