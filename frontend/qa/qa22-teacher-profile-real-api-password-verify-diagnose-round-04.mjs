const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API password rotation")
const task = await taskSpace(entry.id)
const page = task.page("p1")
await page.evaluate(() => {
  window.__qaPasswordVerification = []
  const originalOpen = XMLHttpRequest.prototype.open
  const originalSend = XMLHttpRequest.prototype.send
  XMLHttpRequest.prototype.open = function(method, url, ...rest) {
    this.__qaRequest = { method, url }
    return originalOpen.call(this, method, url, ...rest)
  }
  XMLHttpRequest.prototype.send = function(body) {
    const request = this.__qaRequest || {}
    if (String(request.url).includes("/me/password-verifications")) {
      window.__qaPasswordVerification.push(request)
      this.addEventListener("loadend", () => {
        request.status = this.status
        try { request.code = JSON.parse(this.responseText).code || null } catch { request.code = null }
      })
    }
    return originalSend.call(this, body)
  }
})
console.log(await page.click("loc=role:button[name='验证密码']"))
await page.waitForFunction(() => window.__qaPasswordVerification?.length > 0, undefined, { timeout: 10000 })
await page.waitForTimeout(100)
console.log(await page.evaluate(() => ({
  request: window.__qaPasswordVerification.map(({ method, url, status, code }) => ({ method, url, status, code })),
  updateDisabled: [...document.querySelectorAll(".password-fields button")].find(button => button.innerText.includes("更新密码"))?.disabled,
  notices: [...document.querySelectorAll(".toast-card")].map(node => node.innerText),
})))
