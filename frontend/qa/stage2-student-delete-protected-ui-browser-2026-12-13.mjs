import { createHmac, randomUUID } from 'node:crypto'

const task=await taskSpace('FULL-MATRIX stage2 protected student delete 2026-12-13')
const page=await task.newPage()
const secret='synthetic-stage2-local-ui-secret-key-20261213'
const b64=value=>Buffer.from(JSON.stringify(value)).toString('base64url')
const now=Math.floor(Date.now()/1000)
const unsigned=`${b64({alg:'HS256',typ:'JWT'})}.${b64({sub:'1',username:'synthetic-admin',role:'ADMIN',version:0,jti:randomUUID(),iat:now,exp:now+3600})}`
const token=`${unsigned}.${createHmac('sha256',secret).update(unsigned).digest('base64url')}`
await page.goto('http://127.0.0.1:5216/')
await page.evaluate(value=>{localStorage.setItem('token',value);localStorage.setItem('user',JSON.stringify({id:1,username:'synthetic-admin',realName:'Synthetic Admin',role:'ADMIN'}))},token)
await page.reload({waitUntil:'domcontentloaded'})
await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await page.waitForTimeout(400)
await page.click('nav button:nth-child(6)')
await page.waitForTimeout(200)
await page.fill('textarea[aria-label="消息内容"]','删除学生档案 Protected Synthetic Student，所在班级 Protected Class')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(()=>[...document.querySelectorAll('.assistant-message.from-assistant')].some(n=>n.innerText.includes('无法准备该变更')),undefined,{timeout:15000})
const state=await page.evaluate(()=>{
  const replies=[...document.querySelectorAll('.assistant-message.from-assistant')].map(n=>n.innerText)
  return {replies,drafts:document.querySelectorAll('.assistant-write-draft-card').length}
})
const reply=state.replies.at(-1)||''
if(state.drafts!==0||reply.includes('Protected Synthetic Student')||reply.includes('STUDENT_HAS_GRADES')||reply.includes('Unknown Student')) throw new Error(JSON.stringify(state))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/student-delete-grade-reference-refusal-2026-12-13.png'})
console.log({taskSpaceId:task.spaceId,state,screenshot})
