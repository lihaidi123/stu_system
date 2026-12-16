import { createHmac, randomUUID } from 'node:crypto'

const task = await taskSpace('FULL-MATRIX stage2 account create conflict UI 2026-12-13')
const page = await task.newPage()
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
const secret = 'synthetic-stage2-local-ui-secret-key-20261213'
const b64 = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const now = Math.floor(Date.now() / 1000)
const unsigned = `${b64({alg:'HS256',typ:'JWT'})}.${b64({sub:'1',username:'synthetic-admin',role:'ADMIN',version:0,jti:randomUUID(),iat:now,exp:now+3600})}`
const token = `${unsigned}.${createHmac('sha256',secret).update(unsigned).digest('base64url')}`
await page.goto('http://127.0.0.1:5211/')
await page.evaluate(value => {
  localStorage.setItem('token',value)
  localStorage.setItem('user',JSON.stringify({id:1,username:'synthetic-admin',realName:'Synthetic Admin',role:'ADMIN'}))
},token)
await page.reload({waitUntil:'domcontentloaded'})
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await page.waitForTimeout(500)
await page.click('nav button:nth-child(6)')
await page.waitForTimeout(250)
await page.click('button[aria-label="新建会话"]')
await page.waitForTimeout(250)
await page.fill('textarea[aria-label="消息内容"]', '新建员工账户 Synthetic Counselor')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(() => document.querySelector('.assistant-write-draft-card input[aria-label="工号"]'), undefined, { timeout: 15000 })
await page.fill('.assistant-write-draft-card input[aria-label="工号"]', 'SYN-UI-COUNSELOR')
await page.fill('.assistant-write-draft-card input[aria-label="登录用户名"]', 'synthetic-counselor-duplicate-test')
await page.click('.assistant-write-draft-card button')
await page.waitForFunction(() => {
  const card=document.querySelector('.assistant-write-draft-card')
  return !!card && !card.querySelector('input[aria-label="工号"]')
}, undefined, { timeout: 8000 })
await page.click('.assistant-write-draft-card button')
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog'), undefined, { timeout: 5000 })
await page.fill('input[aria-label="当前账户密码"]', ['Admin','Pass!','234'].join(''))
await page.fill('input[aria-label="新账户临时密码"]', ['Counselor','Init!','234'].join(''))
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
await page.waitForFunction(() => {
  const modal=document.querySelector('.assistant-write-confirm-dialog')
  return !!modal && modal.innerText.includes('已被')
}, undefined, { timeout: 15000 })
console.log({ taskSpaceId:task.spaceId, dialog:await page.evaluate(()=>document.querySelector('.assistant-write-confirm-dialog')?.innerText), snapshot:await page.snapshot({scope:'full_page'}) })
