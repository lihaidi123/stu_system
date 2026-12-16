const task = await taskSpace(11)
const page = task.page('p2')
console.log(await page.evaluate(() => [...document.querySelectorAll('.assistant-write-confirm-dialog button')].map(el=>({text:el.innerText,classes:el.className,rect:el.getBoundingClientRect().toJSON()}))))
