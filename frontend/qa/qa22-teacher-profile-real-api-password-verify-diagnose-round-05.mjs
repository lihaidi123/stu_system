const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API password rotation")
const task = await taskSpace(entry.id)
const page = task.page("p1")
await page.waitForFunction(() => window.__qaPasswordVerification?.some(request => request.status !== undefined), undefined, { timeout: 10000 })
console.log(await page.evaluate(() => ({
  request: window.__qaPasswordVerification.map(({ method, url, status, code }) => ({ method, url, status, code })),
  updateDisabled: [...document.querySelectorAll(".password-fields button")].find(button => button.innerText.includes("更新密码"))?.disabled,
  alerts: [...document.querySelectorAll("[role=alert]")].map(node => node.innerText),
  title: document.querySelector("h1")?.innerText,
})))
