const task=await taskSpace(22)
const page=task.page("p1")
await page.focus("body")
await page.keyboard.press("Control+Home")
const seen=[]
let found=false
for(let i=0;i<70;i++){
 await page.keyboard.press("Tab")
 const active=await page.evaluate(()=>({text:document.activeElement.innerText?.trim()||"",label:document.activeElement.getAttribute("aria-label")||"",cls:document.activeElement.className?.toString()||"",retry:document.activeElement.innerText?.trim()==="重试",focusVisible:document.activeElement.matches(":focus-visible"),outline:getComputedStyle(document.activeElement).outline}))
 seen.push(active)
 if(active.retry){found=true;break}
}
console.log(JSON.stringify({taskSpaceId:task.spaceId,found,seen:seen.slice(-20),alert:await page.evaluate(()=>document.querySelector('.assistant-session-error')?.innerText)},null,2))
