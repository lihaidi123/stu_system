const task = await taskSpace(5)
const page = task.page('p1')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await page.reload({ waitUntil: 'domcontentloaded' })
await page.waitForFunction(() => document.querySelector('.overview-updated')?.innerText.includes('全部合成范围'), undefined, { timeout: 10000 })

async function selectTerm(index) {
  await page.click('.el-select:first-child .el-select__wrapper')
  await page.waitForFunction(() => {
    const item = [...document.querySelectorAll('.el-select-dropdown__item')].find(node => node.innerText.trim() === '旧筛选学期')
    return !!item && item.getBoundingClientRect().width > 0
  }, undefined, { timeout: 3000 })
  await page.click(`.el-select-dropdown__item:nth-child(${index})`)
}

// Let an old snapshot request race with a newer selected scope.
await selectTerm(1)
await page.waitForTimeout(220)
await selectTerm(2)
await page.waitForFunction(() => document.querySelector('.overview-updated')?.innerText.includes('LATEST FILTER RESPONSE'), undefined, { timeout: 5000 })
await page.waitForTimeout(2100)

// Let the old scope's explanation start, then change filters while it is pending.
await selectTerm(1)
await page.waitForFunction(() => document.querySelector('.overview-updated')?.innerText.includes('OLD FILTER RESPONSE')
  && document.querySelector('.overview-ai-summary')?.innerText.includes('正在整理当前范围的摘要'), undefined, { timeout: 5000 })
await selectTerm(2)
await page.waitForFunction(() => document.querySelector('.overview-ai-summary')?.innerText.includes('最新筛选摘要：平均分 94'), undefined, { timeout: 5000 })
await page.waitForTimeout(2400)

const result = await page.evaluate(async () => ({
  viewport: { width: innerWidth, height: innerHeight },
  selected: document.querySelector('.el-select')?.innerText,
  scope: document.querySelector('.overview-updated')?.innerText,
  metrics: document.querySelector('.overview-strip')?.innerText,
  explanation: document.querySelector('.overview-ai-summary')?.innerText,
  logs: await (await fetch('http://127.0.0.1:8199/qa/state')).json(),
}))
const screenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/ai-summary/admin-filter-race-2026-12-13.png', fullPage: true })
console.log({ taskSpaceId: task.spaceId, result, screenshot, snapshot: await page.snapshot({ scope: 'full_page' }) })
