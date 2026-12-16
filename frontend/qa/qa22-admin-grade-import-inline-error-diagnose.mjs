const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 ADMIN grade import rejection retry")
if (!entry) throw new Error("Expected import-rejection TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
console.log(await page.fetch("/api/v1/__qa/grade-import-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "invalid" }),
}))
console.log(await page.click("loc=role:button[name='导入成绩']"))
await page.waitForTimeout(250)
console.log(await page.evaluate(() => ({
  text: document.body.innerText.slice(0, 500),
  alert: document.querySelector(".import-error")?.innerText,
  alertBox: document.querySelector(".import-error")?.getBoundingClientRect().toJSON(),
  avatar: document.querySelector("button.account-profile")?.getBoundingClientRect().toJSON(),
  file: document.querySelector(".file-row")?.innerText,
  rows: [...document.querySelectorAll(".el-table__body tbody tr")].map(row => row.innerText),
})))
