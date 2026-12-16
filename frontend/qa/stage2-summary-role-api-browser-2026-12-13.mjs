import { createHmac, randomUUID } from 'node:crypto'

const task=await taskSpace('FULL-MATRIX stage2 fresh DB summary roles 2026-12-13')
const page=await task.newPage()
await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
const secret='synthetic-stage2-local-ui-secret-key-20261213'
const b64=value=>Buffer.from(JSON.stringify(value)).toString('base64url')
const now=Math.floor(Date.now()/1000)
const roles=[
  {role:'ADMIN',id:1,username:'synthetic-admin',studentId:null,records:'3',scope:'管理员可见范围'},
  {role:'TEACHER',id:2,username:'synthetic-teacher',studentId:null,records:'1',scope:'授权班级与课程交集'},
  {role:'COUNSELOR',id:3,username:'synthetic-counselor',studentId:null,records:'2',scope:'负责班级'},
  {role:'STUDENT',id:4,username:'synthetic-student',studentId:41,records:'2',scope:'本人'},
]
for(const item of roles){
  const unsigned=`${b64({alg:'HS256',typ:'JWT'})}.${b64({sub:String(item.id),username:item.username,role:item.role,version:0,studentId:item.studentId,jti:randomUUID(),iat:now,exp:now+3600})}`
  const token=`${unsigned}.${createHmac('sha256',secret).update(unsigned).digest('base64url')}`
  await page.goto('http://127.0.0.1:5215/')
  await page.evaluate(({tokenValue,user})=>{
    localStorage.setItem('token',tokenValue)
    localStorage.setItem('user',JSON.stringify(user))
    localStorage.setItem(`ai-summary-enabled:${user.id}`,'false')
  },{tokenValue:token,user:{id:item.id,username:item.username,realName:`Synthetic ${item.role}`,role:item.role}})
  await page.reload({waitUntil:'domcontentloaded'})
  await page.waitForFunction(()=>document.querySelector('.overview-updated')&&document.querySelector('.metrics-row'),undefined,{timeout:15000})
  const state=await page.evaluate(()=>({
    role:JSON.parse(localStorage.getItem('user')||'{}').role,
    scope:document.querySelector('.overview-updated')?.innerText||'',
    metrics:document.querySelector('.metrics-row')?.innerText||'',
    charts:document.querySelector('.overview-ai-summary')?.innerText||'',
    body:document.body.innerText,
  }))
  const recordLine=state.metrics.split('\n').slice(0,2).join(' ')
  if(state.role!==item.role || !state.scope.includes(item.scope) || !recordLine.includes(item.records)) throw new Error(`summary scope mismatch: ${JSON.stringify({expected:item,state})}`)
  if(item.role!=='ADMIN' && item.role!=='COUNSELOR' && state.body.includes('Synthetic Hidden Student')) throw new Error(`out-of-scope student leaked to ${item.role}`)
  await page.screenshot({path:`D:/ProjectsX/stu_system/docs/evidence/ai-summary/stage2-${item.role.toLowerCase()}-api-summary-2026-12-13.png`})
  console.log({role:item.role,scope:state.scope,metrics:state.metrics})
}
console.log({taskSpaceId:task.spaceId})
