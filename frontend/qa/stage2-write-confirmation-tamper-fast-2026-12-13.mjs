import { createHmac, randomUUID } from 'node:crypto'

const task=await taskSpace('FULL-MATRIX stage2 confirmation tamper fast 2026-12-13')
const page=await task.newPage()
const secret='synthetic-stage2-local-ui-secret-key-20261213'
const b64=value=>Buffer.from(JSON.stringify(value)).toString('base64url')
const now=Math.floor(Date.now()/1000)
const unsigned=`${b64({alg:'HS256',typ:'JWT'})}.${b64({sub:'1',username:'synthetic-admin',role:'ADMIN',version:0,jti:randomUUID(),iat:now,exp:now+3600})}`
const token=`${unsigned}.${createHmac('sha256',secret).update(unsigned).digest('base64url')}`
await page.goto('http://127.0.0.1:5221/')
await page.evaluate(value=>{localStorage.setItem('token',value);localStorage.setItem('user',JSON.stringify({id:1,username:'synthetic-admin',realName:'Synthetic Admin',role:'ADMIN'}))},token)
await page.reload({waitUntil:'domcontentloaded'})
await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await page.waitForTimeout(200)
await page.click('nav button:nth-child(6)')
await page.waitForTimeout(120)
await page.fill('textarea[aria-label="消息内容"]','新建学生档案 Tamper Fast Student')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(()=>document.querySelector('.assistant-write-draft-card input[aria-label="学生学号"]'),undefined,{timeout:10000})
await page.fill('.assistant-write-draft-card input[aria-label="学生学号"]','SYN-TAMPER-FAST')
await page.click('.assistant-write-draft-card button')
await page.waitForFunction(()=>document.querySelector('.assistant-write-draft-card')?.innerText.includes('SYN-TAMPER-FAST')&&!document.querySelector('.assistant-write-draft-card input[aria-label="学生学号"]'),undefined,{timeout:7000})
await page.click('.assistant-write-draft-card button')
await page.waitForFunction(()=>document.querySelector('.assistant-write-confirm-dialog'),undefined,{timeout:4000})
await page.fill('input[aria-label="当前账户密码"]',['Admin','Pass!','234'].join(''))
await page.evaluate(()=>{
 const open=XMLHttpRequest.prototype.open,send=XMLHttpRequest.prototype.send
 XMLHttpRequest.prototype.open=function(method,url,...rest){this.__tamperUrl=String(url);return open.call(this,method,url,...rest)}
 XMLHttpRequest.prototype.send=function(body){
  if(this.__tamperUrl?.includes('/execute')&&typeof body==='string'){
   const data=JSON.parse(body),last=data.confirmationToken.slice(-1)
   data.confirmationToken=data.confirmationToken.slice(0,-1)+(last==='A'?'B':'A')
   window.__tamperRequests=(window.__tamperRequests||0)+1;body=JSON.stringify(data)
  }
  return send.call(this,body)
 }
})
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
await page.waitForFunction(()=>document.querySelector('.assistant-write-confirm-dialog [role="alert"]'),undefined,{timeout:5000})
const state=await page.evaluate(()=>({
 dialog:document.querySelector('.assistant-write-confirm-dialog')?.innerText,
 card:document.querySelector('.assistant-write-draft-card')?.innerText,
 modalVisible:(document.querySelector('.assistant-write-confirm-dialog')?.getBoundingClientRect().width||0)>0,
 tamperRequests:window.__tamperRequests||0,
 passwords:[...document.querySelectorAll('input[type="password"]')].map(input=>input.value),
}))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/write-confirmation-token-tamper-rejected-2026-12-13.png'})
console.log({taskSpaceId:task.spaceId,state,screenshot})
