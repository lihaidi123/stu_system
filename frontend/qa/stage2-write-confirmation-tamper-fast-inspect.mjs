const task=await taskSpace(47)
const page=task.page('p2')
console.log({state:await page.evaluate(()=>({body:document.querySelector('.assistant-messages')?.innerText,dialog:document.querySelector('.assistant-write-confirm-dialog')?.innerText,dialogVisible:(document.querySelector('.assistant-write-confirm-dialog')?.getBoundingClientRect().width||0)>0,passwords:[...document.querySelectorAll('input[type="password"]')].map(x=>x.value)})),snapshot:await page.snapshot({scope:'full_page'})})
