const task=await taskSpace(29)
const page=task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await page.click('button[aria-label="新建会话"]')
await page.waitForTimeout(200)
await page.fill('textarea[aria-label="消息内容"]','将 Synthetic Teacher 的课程授权替换为未知课程 Unknown Synthetic Course')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(()=>[...document.querySelectorAll('.assistant-message.from-assistant')].some(node=>node.innerText.includes('无法准备该变更')),undefined,{timeout:15000})
const result=await page.evaluate(()=>{
  const assistants=[...document.querySelectorAll('.assistant-message.from-assistant')].map(node=>node.innerText)
  return {assistants, draftCards:document.querySelectorAll('.assistant-write-draft-card').length}
})
const assistantText=result.assistants.at(-1)||''
if(result.draftCards!==0 || assistantText.includes('Unknown Synthetic Course') || !assistantText.includes('无法准备该变更')) throw new Error(JSON.stringify(result))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/course-scope-unknown-target-2026-12-13.png'})
console.log({taskSpaceId:task.spaceId,result,screenshot,snapshot:await page.snapshot({scope:'full_page'})})
