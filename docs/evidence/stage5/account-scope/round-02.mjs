const task = await taskSpace('stage5 account scope dialog review')
const page = task.page('p1')
if (await page.evaluate(() => Boolean(document.querySelector('.scope-dialog')))) {
  await page.click('.scope-dialog .el-dialog__headerbtn', { label: 'Close current scope editor' })
  await page.waitForSelector('.scope-dialog', { state: 'hidden', timeout: 5000 })
}

const lines = String(await page.snapshot({ scope: 'full_page' })).split('\n')
const nameLine = lines.findIndex(line => line.includes('text "Scope Demo Teacher"'))
const nextRow = lines.findIndex((line, index) => index > nameLine && line.trim() === 'table_row')
const buttonLine = lines.slice(nameLine, nextRow < 0 ? undefined : nextRow).find(line => line.includes('button [ref='))
const ref = buttonLine?.match(/\[ref=(\d+)\]/)?.[1]
if (!ref) throw new Error('Teacher scope button was not present in the account row.')
await page.click(`@${ref}`, { label: 'Reopen teacher grant editor' })
await page.waitForSelector('.scope-check-list .el-checkbox.is-checked', { state: 'visible', timeout: 10000 })
await new Promise(resolve => setTimeout(resolve, 900))
const measurements = await page.evaluate(() => ({
  width: innerWidth,
  height: innerHeight,
  checkedScopes: document.querySelectorAll('.scope-check-list .el-checkbox.is-checked').length,
  duplicateGrantHeaders: Math.max(0, Array.from(document.querySelectorAll('.el-table__header-wrapper th')).filter(th => th.innerText.trim() === '授权').length - 1),
  dialogOpacity: getComputedStyle(document.querySelector('.scope-dialog')).opacity,
}))
console.log(JSON.stringify(measurements))
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage5/account-scope/account-grant-saved-1620x949.png' })
