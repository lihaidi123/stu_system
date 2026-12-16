const task=await taskSpace(29)
const page=task.page('p2')
const cleanup=await page.evaluate(async()=>{
  const token=localStorage.getItem('token')
  const list=await(await fetch('/api/v1/ai/assistant/conversations',{headers:{Authorization:`Bearer ${token}`} })).json()
  const id=list.data.items[0]?.conversationId
  const result=id?await fetch(`/api/v1/ai/assistant/conversations/${id}`,{method:'DELETE',headers:{Authorization:`Bearer ${token}`}}):null
  return {conversationId:id,status:result?.status}
})
console.log(cleanup)
