const task=await taskSpace(42)
const page=task.page('p3')
await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
const state=await page.evaluate(()=>({
  card:document.querySelector('.assistant-write-draft-card')?.innerText,
  modalVisible:(document.querySelector('.assistant-write-confirm-dialog')?.getBoundingClientRect().width||0)>0,
  passwordInputs:document.querySelectorAll('input[type="password"]').length,
}))
if(!state.card?.includes('已失效')||state.modalVisible||state.passwordInputs!==0) throw new Error(JSON.stringify(state))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/write-confirmation-expired-closed-2026-12-13.png'})
console.log({taskSpaceId:task.spaceId,state,screenshot})
