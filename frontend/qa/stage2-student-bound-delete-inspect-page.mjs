const task=await taskSpace(37)
const page=task.page('p3')
console.log({messages:await page.evaluate(()=>document.querySelector('.assistant-messages')?.innerText),snapshot:await page.snapshot({scope:'full_page'})})
