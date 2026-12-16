const task = await taskSpace(11)
const page = task.page('p2')
console.log({
  state: await page.evaluate(async () => ({
    body: document.body.innerText,
    tokenPresent: Boolean(localStorage.getItem('token')),
    location: location.href,
    conversations: await fetch('/api/v1/ai/assistant/conversations', { headers: { Authorization: `Bearer ${localStorage.getItem('token')}` } }).then(async r => ({status:r.status, body:await r.text()})),
  })),
  snapshot: await page.snapshot({ scope: 'full_page' }),
})
