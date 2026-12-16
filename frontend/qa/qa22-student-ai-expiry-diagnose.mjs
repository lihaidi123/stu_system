const found=(await listTaskSpaces()).find(space=>space.name==="QA-22 STUDENT AI session expiry"&&space.ownership==="agent")
if(!found)throw new Error("TaskSpace missing")
const task=await taskSpace(found.id)
const page=task.page("p1")
const summary=await fetch("http://127.0.0.1:8188/qa/summary").then(r=>r.json())
console.log(JSON.stringify({taskSpaceId:task.spaceId,summary,state:await page.evaluate(()=>({
 role:JSON.parse(localStorage.getItem('user')||'null')?.role,
 token:localStorage.getItem('token'),
 url:location.href,
 body:document.body.innerText.slice(0,1600),
 rows:[...document.querySelectorAll('.assistant-session-row')].map(n=>n.innerText),
 alerts:[...document.querySelectorAll('[role="alert"]')].map(n=>n.innerText),
 empty:document.querySelector('.assistant-session-list .el-empty')?.innerText||''
}))},null,2))
console.log((await page.snapshot()).slice(-1800))
