const task=await taskSpace(37)
const page=task.page('p3')
await page.evaluate(async()=>{
 const token=localStorage.getItem('token');
 const response=await fetch('/api/v1/ai/assistant/conversations',{headers:{Authorization:`Bearer ${token}`}});
 const list=await response.json();
 await Promise.all(list.data.items.map(item=>fetch(`/api/v1/ai/assistant/conversations/${item.conversationId}`,{method:'DELETE',headers:{Authorization:`Bearer ${token}`}})));
})
await page.click('button[aria-label="新建会话"]')
await page.waitForTimeout(200)
await page.fill('textarea[aria-label="消息内容"]','删除已绑定学生档案 Bound Synthetic Student，所在班级 Protected Class')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(()=>[...document.querySelectorAll('.assistant-message.from-assistant')].some(n=>n.innerText.includes('无法准备该变更')),undefined,{timeout:15000})
const state=await page.evaluate(()=>({replies:[...document.querySelectorAll('.assistant-message.from-assistant')].map(n=>n.innerText),drafts:document.querySelectorAll('.assistant-write-draft-card').length}))
const reply=state.replies.at(-1)||''
if(state.drafts!==0||reply.includes('Bound Synthetic Student')||reply.includes('STUDENT_ACCOUNT_BOUND'))throw new Error(JSON.stringify(state))
const screenshot=await page.screenshot({path:'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/student-delete-bound-account-refusal-2026-12-13.png'})
console.log({taskSpaceId:task.spaceId,state,screenshot})
