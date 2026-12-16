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
await page.evaluate(()=>{
  const token=localStorage.getItem('token')
  window.__summaryRaceMutation=new Promise(resolve=>setTimeout(async()=>{
    try {
      const response=await fetch('/api/v1/grades/101',{method:'PATCH',headers:{'content-type':'application/json',Authorization:`Bearer ${token}`},body:JSON.stringify({version:0,score:95})})
      resolve({status:response.status,body:await response.text()})
    } catch(error) { resolve({error:String(error)}) }
  },700))
})
await page.click('.overview-ai-disabled button')
const mutation=await page.evaluate(()=>window.__summaryRaceMutation)
if(mutation.status!==200) throw new Error(`grade mutation failed: ${JSON.stringify(mutation)}`)
await page.waitForFunction(()=>document.querySelector('.metrics-row')?.innerText.includes('95')
  && document.querySelector('.overview-ai-summary-text')?.innerText.includes('当前范围内'),undefined,{timeout:30000})
const result=await page.evaluate(()=>({
  scope:document.querySelector('.overview-updated')?.innerText,
  metrics:document.querySelector('.metrics-row')?.innerText,
  explanation:document.querySelector('.overview-ai-summary-text')?.innerText,
  errors:[...document.querySelectorAll('.overview-ai-summary-error')].map(node=>node.innerText),
}))
if(!result.metrics.includes('95')||!result.explanation.includes('当前范围内')||result.errors.some(text=>text.includes('旧范围'))) throw new Error(JSON.stringify(result))
await page.evaluate(()=>document.querySelector('.overview-ai-summary')?.scrollIntoView({block:'center',behavior:'instant'}))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/ai-summary/stage2-admin-db-stale-summary-recovered-2026-12-13.png'})
console.log({taskSpaceId:task.spaceId,mutation,result,screenshot})
