const task = await taskSpace(14)
const page = task.page("p1")
console.log(JSON.stringify({
  taskSpaceId: task.spaceId,
  events: await page.events(),
  state: await page.evaluate(() => ({
    body: document.body.innerText.slice(-700),
    alerts: [...document.querySelectorAll("[role=alert]")].map(node => node.innerText),
    messages: [...document.querySelectorAll(".el-message")].map(node => node.innerText),
    currentPasswordPresent: Boolean(document.querySelector('input[aria-label="当前密码"]')),
    currentPasswordLength: document.querySelector('input[aria-label="当前密码"]')?.value.length,
    newPasswordLength: document.querySelector('input[aria-label="新密码"]')?.value.length,
    active: {
      tag: document.activeElement?.tagName,
      text: document.activeElement?.innerText?.trim(),
      aria: document.activeElement?.getAttribute("aria-label"),
      disabled: document.activeElement?.disabled,
    },
  })),
}, null, 2))
