const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API password rotation")
const task = await taskSpace(entry.id)
const page = task.page("p1")
console.log(await page.evaluate(() => ({
  fields: [...document.querySelectorAll('input[aria-label="当前密码"],input[aria-label="新密码"]')].map(input => ({ label: input.getAttribute("aria-label"), filled: Boolean(input.value), disabled: input.disabled })),
  buttons: [...document.querySelectorAll(".password-fields button")].map(button => ({ text: button.innerText, disabled: button.disabled })),
  messages: [...document.querySelectorAll("[class*=message]")].map(node => ({ cls: node.className, text: node.innerText })),
  notices: [...document.querySelectorAll(".toast-card")].map(node => node.innerText),
})))
