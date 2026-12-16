const spaceName = "QA-22 synthetic TEACHER grade-list states"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const baseUrl = "http://127.0.0.1:5198"
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const rowCount = () => page.evaluate(() => document.querySelectorAll(".table-panel .el-table__body tbody tr").length)

await page.goto(baseUrl)
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-TEACHER")
  localStorage.setItem("user", JSON.stringify({ id: 9902, username: "qa-teacher-trend", realName: "合成教师", role: "TEACHER" }))
  localStorage.setItem("ai-summary-enabled:9902", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩录入']")
await page.waitForFunction(() => document.querySelectorAll(".table-panel .el-table__body tbody tr").length === 1, undefined, { timeout: 10000 })
await page.evaluate(() => document.querySelector(".grade-filters")?.closest(".table-panel")?.scrollIntoView({ block: "start" }))
const populated = await page.evaluate(() => ({
  rows: [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].map(row => row.innerText),
  width: document.documentElement.scrollWidth,
  viewport: { width: innerWidth, height: innerHeight },
  writer: Boolean(document.querySelector("#grade-entry")),
  table: (() => {
    const wrapper = document.querySelector(".grade-record-table .el-scrollbar__wrap")
    const headers = [...document.querySelectorAll(".grade-record-table .el-table__header th")]
    const bounds = label => {
      const cell = headers.find(item => item.innerText.trim() === label)
      if (!cell) return null
      const rect = cell.getBoundingClientRect()
      return { left: rect.left, right: rect.right }
    }
    const wrapperRect = wrapper?.getBoundingClientRect()
    return {
      clientWidth: wrapper?.clientWidth,
      scrollWidth: wrapper?.scrollWidth,
      wrapperRight: wrapperRect?.right,
      score: bounds("成绩"),
      gpa: bounds("GPA"),
      actions: bounds("操作"),
    }
  })(),
}))
if (populated.rows.length !== 1 || !populated.rows[0].includes("SYN-TEACHER-01") || !populated.writer) throw new Error("TEACHER populated grade-list fixture failed")
if (populated.table.scrollWidth > populated.table.clientWidth + 1 || populated.table.gpa?.right > populated.table.wrapperRight || populated.table.score?.right > populated.table.actions?.left) throw new Error("TEACHER grade table has hidden or overlapped columns")
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grades-populated-2026-12-11.png` })

await page.fetch("/api/v1/__qa/grade-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "delay" }) })
await page.click("loc=role:button[name='概览']")
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩录入']")
await page.waitForSelector("css=.grade-loading-state[role='status']", { state: "visible", timeout: 5000 })
await page.evaluate(() => document.querySelector(".grade-filters")?.closest(".table-panel")?.scrollIntoView({ block: "start" }))
const loading = await page.evaluate(() => ({
  status: document.querySelector(".grade-loading-state")?.innerText,
  count: document.querySelector(".table-panel .panel-heading > span")?.innerText,
  rows: document.querySelectorAll(".table-panel .el-table__body tbody tr").length,
}))
if (!loading.status.includes("正在读取成绩") || loading.rows !== 0 || loading.count !== "正在读取…") throw new Error("TEACHER refresh retained stale rows/count")
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grades-loading-2026-12-11.png` })
await page.waitForFunction(() => document.querySelectorAll(".table-panel .el-table__body tbody tr").length === 1, undefined, { timeout: 10000 })

await page.fetch("/api/v1/__qa/grade-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "empty" }) })
await page.click("loc=role:button[name='概览']")
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩录入']")
await page.waitForFunction(() => !document.querySelector(".grade-loading-state") && document.querySelectorAll(".table-panel .el-table__body tbody tr").length === 0, undefined, { timeout: 10000 })
const empty = await page.evaluate(() => ({
  message: document.querySelector(".table-panel .el-table__empty-text")?.innerText,
  count: document.querySelector(".table-panel .panel-heading > span")?.innerText,
}))
if (empty.message !== "当前筛选条件下没有成绩" || empty.count !== "0 条记录") throw new Error("TEACHER empty success state is indistinguishable from failure")
await page.evaluate(() => document.querySelector(".grade-filters")?.closest(".table-panel")?.scrollIntoView({ block: "start" }))
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grades-empty-2026-12-11.png` })

await page.fetch("/api/v1/__qa/grade-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "failure" }) })
await page.click("loc=role:button[name='概览']")
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩录入']")
await page.waitForSelector("css=.page-load-error[role='alert']", { state: "visible", timeout: 10000 })
await page.evaluate(() => document.querySelector(".page-load-error")?.scrollIntoView({ block: "center" }))
const failed = await page.evaluate(() => ({
  message: document.querySelector(".page-load-error")?.innerText,
  count: document.querySelector(".table-panel .panel-heading > span")?.innerText,
  rows: document.querySelectorAll(".table-panel .el-table__body tbody tr").length,
}))
if (!failed.message.includes("合成授权成绩暂时无法读取") || failed.count !== "记录数未知" || failed.rows !== 0) throw new Error("TEACHER failure state kept stale rows or lacked an alert")
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grades-failure-2026-12-11.png` })

await page.focus("body")
await page.keyboard.press("Control+Home")
let tabbedToRetry = false
for (let index = 0; index < 150; index += 1) {
  await page.keyboard.press("Tab")
  tabbedToRetry = await page.evaluate(() => document.activeElement === document.querySelector(".page-load-error button"))
  if (tabbedToRetry) break
}
if (!tabbedToRetry) throw new Error("TEACHER keyboard traversal did not reach grade-list retry")
const focus = await page.evaluate(() => ({
  label: document.activeElement.innerText.trim(),
  outline: getComputedStyle(document.activeElement).outline,
  outlineOffset: getComputedStyle(document.activeElement).outlineOffset,
}))
if (!focus.outline.includes("solid 2px")) throw new Error(`TEACHER retry focus is not visible: ${focus.outline}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grades-retry-keyboard-2026-12-11.png` })
await page.keyboard.press("Enter")
await page.waitForSelector("css=.page-load-error[role='alert']", { state: "hidden", timeout: 10000 })
await page.waitForFunction(() => document.querySelectorAll(".table-panel .el-table__body tbody tr").length === 1, undefined, { timeout: 10000 })
await page.evaluate(() => document.querySelector(".grade-filters")?.closest(".table-panel")?.scrollIntoView({ block: "start" }))
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grades-recovered-2026-12-11.png` })

console.log(JSON.stringify({ taskSpaceId: task.spaceId, populated, loading, empty, failed, focus }, null, 2))
