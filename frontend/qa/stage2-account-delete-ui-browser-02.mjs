const task = await taskSpace(11)
const page = task.page('p2')
console.log(await page.evaluate(() => [...document.querySelectorAll('nav button, [role="navigation"] button')].map(el => ({ text: el.innerText, className: el.className, label: el.getAttribute('aria-label') }))))
