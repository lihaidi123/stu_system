const task = await taskSpace(13)
const page = task.page("p1")
console.log(JSON.stringify({ before: await page.events() }, null, 2))
await page.click("loc=role:button[name='导入成绩']")
await page.waitForTimeout(700)
console.log(JSON.stringify({
  after: await page.events(),
  state: await page.evaluate(() => ({
    body: document.querySelector(".grade-file-panel")?.innerText,
    report: document.querySelector(".import-result")?.innerText,
    progress: document.querySelector(".grade-file-panel .el-progress")?.innerText,
    buttons: [...document.querySelectorAll(".grade-file-panel button")].map(button => ({ text: button.innerText.trim(), disabled: button.disabled, ariaBusy: button.getAttribute("aria-busy"), cls: button.className })),
    fileNames: [...document.querySelectorAll("input[type=file]")].flatMap(input => [...input.files].map(file => file.name)),
    alerts: [...document.querySelectorAll("[role=alert]")].map(node => node.innerText),
  })),
}, null, 2))
