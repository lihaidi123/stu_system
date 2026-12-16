const task = await taskSpace(15)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
const privacy = await page.evaluate(async () => {
  const token = localStorage.getItem('token')
  const list = await (await fetch('/api/v1/ai/assistant/conversations', { headers: { Authorization: `Bearer ${token}` } })).json()
  const id = list.data.items[0].conversationId
  const conversation = await (await fetch(`/api/v1/ai/assistant/conversations/${id}`, { headers: { Authorization: `Bearer ${token}` } })).json()
  const history = JSON.stringify(conversation)
  const temporarySecret = ['Counselor', 'Init!', '234'].join('')
  return { userAndAssistantHistory: conversation.data.messages.map(item => ({ role:item.role,text:item.text })), temporaryPasswordInHistory: history.includes(temporarySecret), passwordInputsRemaining: document.querySelectorAll('input[type="password"]').length }
})
await page.evaluate(() => document.querySelector('.assistant-write-draft-card')?.scrollIntoView({block:'start',behavior:'instant'}))
const topScreenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-executed-target-2026-12-13.png' })
await page.evaluate(() => document.querySelector('.assistant-write-draft-card')?.scrollIntoView({block:'end',behavior:'instant'}))
const bottomScreenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-executed-confirmation-2026-12-13.png' })
console.log({taskSpaceId:task.spaceId,privacy,topScreenshot,bottomScreenshot,card:await page.evaluate(()=>document.querySelector('.assistant-write-draft-card')?.innerText)})
