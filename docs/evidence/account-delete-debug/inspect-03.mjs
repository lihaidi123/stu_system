const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
console.log(await page.evaluate(() => ({ w: innerWidth, h: innerHeight, docW: document.documentElement.scrollWidth, docH: document.documentElement.scrollHeight, buttons: [...document.querySelectorAll('button')].map(b => b.textContent.trim()).filter(Boolean).slice(0, 30) })))
