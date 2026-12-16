const task=await taskSpace(31)
const page=task.page('p2')
console.log({
 state:await page.evaluate(()=>({user:localStorage.getItem('user'),tokenPresent:!!localStorage.getItem('token'),body:document.body.innerText.slice(0,1800),updated:document.querySelector('.overview-updated')?.innerText,metrics:document.querySelector('.overview-strip')?.innerText})),
 snapshot:await page.snapshot({scope:'full_page'})
})
