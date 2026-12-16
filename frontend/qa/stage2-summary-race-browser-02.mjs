const task = await taskSpace(5)
const page = task.page('p1')
await page.reload({ waitUntil: 'domcontentloaded' })
await page.waitForTimeout(800)
console.log({
  taskSpaceId: task.spaceId,
  state: await page.evaluate(() => ({
    viewport: { width: innerWidth, height: innerHeight },
    scope: document.querySelector('.overview-updated')?.innerText,
    metricText: [...document.querySelectorAll('.metric-card, .overview-metric, .summary-metric')].map(node => node.innerText),
    visible: document.body.innerText.slice(0, 1800),
    selects: [...document.querySelectorAll('.el-select')].map(node => node.innerText),
  })),
  snapshot: await page.snapshot(),
})
