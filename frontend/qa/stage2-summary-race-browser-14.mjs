const task = await taskSpace(5)
const page = task.page('p1')
console.log({ state: await page.evaluate(() => ({
  selected: document.querySelector('.el-select')?.innerText,
  scope: document.querySelector('.overview-updated')?.innerText,
  loading: document.querySelector('[aria-live="polite"]')?.innerText,
  options: [...document.querySelectorAll('.el-select-dropdown__item')].map(el => {
    const r=el.getBoundingClientRect();return {text:el.innerText,x:r.x,y:r.y,w:r.width,h:r.height,display:getComputedStyle(el).display}
  }),
  overlays: [...document.querySelectorAll('.el-loading-mask')].map(el => ({display:getComputedStyle(el).display, pointer:getComputedStyle(el).pointerEvents})),
})), snapshot: await page.snapshot() })
