const task=await taskSpace(42)
const page=task.page('p3')
console.log({state:await page.evaluate(()=>({messages:document.querySelector('.assistant-messages')?.innerText,dialog:document.querySelector('.assistant-write-confirm-dialog')?.innerText,dialogVisible:document.querySelector('.assistant-write-confirm-dialog')?.getBoundingClientRect().width>0})),snapshot:await page.snapshot({scope:'full_page'})})
