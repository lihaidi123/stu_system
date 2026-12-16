const task=await taskSpace(52)
const page=task.page('p2')
await page.waitForFunction(()=>{
 const dialog=document.querySelector('.assistant-write-confirm-dialog')
 return !dialog || dialog.getBoundingClientRect().width===0
},undefined,{timeout:5000})
await page.evaluate(()=>document.querySelector('.assistant-write-draft-card')?.scrollIntoView({block:'center',behavior:'instant'}))
await page.waitForTimeout(250)
const state=await page.evaluate(()=>({
 card:document.querySelector('.assistant-write-draft-card')?.innerText,
 dialogVisible:(document.querySelector('.assistant-write-confirm-dialog')?.getBoundingClientRect().width||0)>0,
 passwordInputs:[...document.querySelectorAll('input[type="password"]')].length,
}))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/write-confirmation-tamper-valid-retry-2026-12-13.png'})
console.log({state,screenshot})
