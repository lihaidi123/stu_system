const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
console.log(await page.evaluate(() => {
  const dialog = document.querySelector('.account-lifecycle-dialog')
  return { dialogExists: Boolean(dialog), dialogDisplay: dialog ? getComputedStyle(dialog).display : null, dialogAriaHidden: dialog?.getAttribute('aria-hidden'), panelExists: Boolean(document.querySelector('.account-lifecycle')), toast: [...document.querySelectorAll('.toast-card')].map(n => n.innerText.trim()) }
}))
