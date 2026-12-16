const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
console.log(await page.evaluate(() => ({
  buttons: [...document.querySelectorAll('.account-lifecycle button')].map(b => ({ text: b.innerText.trim(), disabled: b.disabled, rect: b.getBoundingClientRect().toJSON() })),
  dialogVisible: Boolean(document.querySelector('.account-lifecycle-dialog')),
  messages: [...document.querySelectorAll('.el-message')].map(n => n.innerText),
})))
