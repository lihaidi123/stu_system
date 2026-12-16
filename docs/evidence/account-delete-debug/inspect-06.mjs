const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
await page.waitForTimeout(1000)
console.log({ url: await page.url(), title: await page.title() })
console.log(await page.evaluate(() => {
  const overlay = document.querySelector('.el-overlay')
  const dialog = document.querySelector('.account-lifecycle-dialog')
  return { overlayDisplay: overlay ? getComputedStyle(overlay).display : null, overlayExists: Boolean(overlay), dialogDisplay: dialog ? getComputedStyle(dialog).display : null, panelExists: Boolean(document.querySelector('.account-lifecycle')), toasts: [...document.querySelectorAll('.toast-card')].map(n => n.innerText.trim()), bodyText: document.body.innerText.slice(0, 500) }
}))
