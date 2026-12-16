const existing=(await listTaskSpaces()).find(space=>space.name==="QA-22 COUNSELOR AI session-list delayed loading"&&space.ownership==="agent")
if(!existing)throw new Error("Expected active TaskSpace is missing")
const task=await taskSpace(existing.id)
const page=task.page("p1")
console.log(JSON.stringify({tabs:await task.tabs(),state:await page.evaluate(()=>({
url:location.href,role:JSON.parse(localStorage.getItem('user')||'null')?.role,
assistant:!!document.querySelector('.assistant-layout'),
list:document.querySelector('.assistant-session-list')?.outerHTML.slice(0,1800),
loading:[...document.querySelectorAll('[class*=loading],[aria-busy=true],.el-loading-mask')].map(n=>({tag:n.tagName,cls:n.className,aria:n.getAttribute('aria-busy'),text:n.innerText?.slice(0,80),rect:n.getBoundingClientRect().toJSON()})).slice(0,12),
body:document.querySelector('.assistant-layout')?.innerText.slice(0,600)
}))},null,2))
console.log((await page.snapshot()).slice(-2400))
