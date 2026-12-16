const task=await taskSpace(29)
const page=task.page('p2')
console.log({body:await page.evaluate(()=>({url:location.href,text:document.querySelector('.assistant-messages')?.innerText,composer:document.querySelector('textarea')?.value})),snapshot:await page.snapshot({scope:'full_page'})})
