import { createHmac, randomUUID } from 'node:crypto'

const task = await taskSpace('FULL-MATRIX stage2 counselor scope clear UI 2026-12-13')
const page = await task.newPage()
const secret = 'synthetic-stage2-local-ui-secret-key-20261213'
const b64 = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const now = Math.floor(Date.now() / 1000)
const unsigned = `${b64({alg:'HS256',typ:'JWT'})}.${b64({sub:'1',username:'synthetic-admin',role:'ADMIN',version:0,jti:randomUUID(),iat:now,exp:now+3600})}`
const token = `${unsigned}.${createHmac('sha256',secret).update(unsigned).digest('base64url')}`
await page.goto('http://127.0.0.1:5212/')
await page.evaluate(value => {
  localStorage.setItem('token',value)
  localStorage.setItem('user',JSON.stringify({id:1,username:'synthetic-admin',realName:'Synthetic Admin',role:'ADMIN'}))
},token)
await page.reload({waitUntil:'domcontentloaded'})
await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await page.waitForTimeout(500)
await page.click('nav button:nth-child(6)')
await page.waitForTimeout(250)
await page.fill('textarea[aria-label="消息内容"]','清空辅导员班级授权 Synthetic Counselor')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(()=>document.querySelector('.assistant-write-draft-card'),undefined,{timeout:15000})
await page.waitForFunction(()=>document.querySelector('.assistant-write-draft-card')?.innerText.includes('Synthetic Class A')
  && document.querySelector('.assistant-write-draft-card')?.innerText.includes('Synthetic Class B'),undefined,{timeout:5000})
await page.click('.assistant-write-draft-card button')
await page.waitForFunction(()=>document.querySelector('.assistant-write-confirm-dialog'),undefined,{timeout:5000})
const confirmation = await page.evaluate(()=>document.querySelector('.assistant-write-confirm-dialog')?.innerText)
await page.fill('input[aria-label="当前账户密码"]',['Admin','Pass!','234'].join(''))
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
await page.waitForFunction(()=>document.querySelector('.assistant-write-draft-card')?.innerText.includes('已执行'),undefined,{timeout:15000})
console.log({taskSpaceId:task.spaceId,confirmation,card:await page.evaluate(()=>document.querySelector('.assistant-write-draft-card')?.innerText),snapshot:await page.snapshot({scope:'full_page'})})
