const task = await taskSpace(11)
const page = task.page('p2')
console.log({
  geometry: await page.evaluate(() => ({
    viewport: { width: innerWidth, height: innerHeight }, scrollY,
    send: (() => { const el=document.querySelector('button[aria-label="发送"]'); const r=el?.getBoundingClientRect(); return r&&{x:r.x,y:r.y,w:r.width,h:r.height,disabled:el.disabled,html:el.outerHTML} })(),
    composer: (() => {const el=document.querySelector('.assistant-composer');const r=el?.getBoundingClientRect();return r&&{x:r.x,y:r.y,w:r.width,h:r.height}})(),
  })),
  snapshot: await page.snapshot(),
})
