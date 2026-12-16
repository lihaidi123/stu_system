const task=await taskSpace(46)
const page=task.page('p2')
console.log({state:await page.evaluate(()=>({body:document.body.innerText.slice(-1600),dialog:document.querySelector('.assistant-write-confirm-dialog')?.innerText,visible:(document.querySelector('.assistant-write-confirm-dialog')?.getBoundingClientRect().width||0)>0})),snapshot:await page.snapshot({scope:'full_page'})})
