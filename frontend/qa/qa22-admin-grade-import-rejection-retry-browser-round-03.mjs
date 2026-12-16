const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 ADMIN grade import rejection retry")
if (!entry) throw new Error("Expected import-rejection TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
console.log(await page.fetch("/api/v1/__qa/grade-import-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "invalid" }),
}))
console.log(await page.click("loc=role:button[name='导入成绩']"))
await page.waitForTimeout(500)
console.log(await page.evaluate(() => ({
  body: document.body.innerText.slice(0, 400),
  messages: [...document.querySelectorAll("[class*=message]")].map(node => ({ className: node.className, text: node.innerText })),
  file: document.querySelector(".file-row")?.innerText,
  rows: [...document.querySelectorAll(".el-table__body tbody tr")].map(row => row.innerText),
})))
