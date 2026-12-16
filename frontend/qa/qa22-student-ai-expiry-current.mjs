const task=await taskSpace(33)
const page=task.page("p1")
console.log(JSON.stringify({url:await page.evaluate(()=>location.href),state:await page.evaluate(()=>({role:JSON.parse(localStorage.getItem('user')||'null')?.role,body:document.body.innerText.slice(0,450)}))},null,2))
