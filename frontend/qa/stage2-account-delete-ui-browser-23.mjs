const task = await taskSpace(11)
const page = task.page('p2')
console.log(await page.evaluate(() => {
  const items=['.assistant-messages','.assistant-write-draft-card','.assistant-composer']
  return Object.fromEntries(items.map(s=>{const e=document.querySelector(s),r=e?.getBoundingClientRect();return [s,{rect:r&&r.toJSON(),scrollTop:e?.scrollTop,scrollHeight:e?.scrollHeight,clientHeight:e?.clientHeight,overflowY:e&&getComputedStyle(e).overflowY}] }))
}))
