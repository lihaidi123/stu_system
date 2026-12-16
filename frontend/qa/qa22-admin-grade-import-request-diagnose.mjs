const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 ADMIN grade import rejection retry")
if (!entry) throw new Error("Expected import-rejection TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
await page.evaluate(() => {
  window.__qaImportRequests = []
  const originalOpen = XMLHttpRequest.prototype.open
  const originalSend = XMLHttpRequest.prototype.send
  XMLHttpRequest.prototype.open = function(method, url, ...rest) {
    this.__qaRequest = { method, url }
    return originalOpen.call(this, method, url, ...rest)
  }
  XMLHttpRequest.prototype.send = function(body) {
    const record = this.__qaRequest || {}
    window.__qaImportRequests.push(record)
    this.addEventListener("loadend", () => { record.status = this.status })
    return originalSend.call(this, body)
  }
})
console.log(await page.fetch("/api/v1/__qa/grade-import-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "invalid" }),
}))
console.log(await page.click("loc=role:button[name='导入成绩']"))
await page.waitForTimeout(300)
console.log(await page.evaluate(() => ({
  calls: window.__qaImportRequests,
  text: document.body.innerText.slice(0, 500),
  inline: document.querySelector(".import-error")?.innerText,
  error: document.querySelector(".import-error")?.getAttribute("role"),
  selectedFile: document.querySelector(".file-row")?.innerText,
})))
