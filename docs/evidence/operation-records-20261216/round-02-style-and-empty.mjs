const task = await taskSpace(18)
const page = task.page('p2')
await page.goto('http://127.0.0.1:5173/', { timeout: 30000 })
await page.waitForSelector('text=操作记录', { timeout: 15000 })
await page.click('loc=role:button[name="操作记录"]', { label: '重新打开操作记录' })
await page.waitForSelector('.audit-panel .el-table__row', { timeout: 15000 })
await page.waitForFunction(() => !document.querySelector('.audit-panel .el-loading-mask'), undefined, { timeout: 15000 })
const styles = await page.evaluate(() => {
  const panel = document.querySelector('.audit-panel')
  const header = document.querySelector('.audit-panel .el-table th.el-table__cell')
  const filter = document.querySelector('.audit-filter-toolbar')
  const panelStyle = getComputedStyle(panel)
  const headerStyle = getComputedStyle(header)
  const filterStyle = getComputedStyle(filter)
  return {
    panel: {
      padding: panelStyle.padding,
      borderRadius: panelStyle.borderTopLeftRadius,
      background: panelStyle.backgroundColor,
      borderColor: panelStyle.borderTopColor,
    },
    filterGrid: filterStyle.gridTemplateColumns,
    tableHeader: {
      height: headerStyle.height,
      background: headerStyle.backgroundColor,
      color: headerStyle.color,
      fontSize: headerStyle.fontSize,
    },
    activeNav: document.querySelector('.new-nav-item.active')?.innerText.trim(),
    panelHeading: document.querySelector('.audit-panel .panel-heading')?.innerText.replace(/\s+/g, ' ').trim(),
  }
})
const search = 'css=.audit-panel input[placeholder="搜索操作者、操作、目标、错误码或追踪号"]'
await page.fill(search, 'zzz-no-such-operation')
await page.waitForSelector('.audit-panel .el-table__empty-text', { state: 'visible', timeout: 5000 })
const emptyState = await page.evaluate(() => ({
  heading: document.querySelector('.audit-panel .panel-heading')?.innerText.replace(/\s+/g, ' ').trim(),
  emptyText: document.querySelector('.audit-panel .el-table__empty-text')?.innerText.trim(),
}))
await page.fill(search, '')
await page.waitForSelector('.audit-panel .el-table__row', { timeout: 5000 })
let screenshot = null
let screenshotError = null
try {
  screenshot = await page.screenshot({ path: 'C:/ProjectsX/stu_system/docs/evidence/operation-records-20261216/operation-records.png' })
} catch (error) {
  screenshotError = String(error)
}
console.log({ styles, emptyState, screenshot, screenshotError })
