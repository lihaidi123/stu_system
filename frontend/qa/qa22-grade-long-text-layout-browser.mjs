const task = await taskSpace("QA-22 four-role grade long-text layout")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  ["ADMIN", 9901, "qa-admin-trend", "成绩管理", 3],
  ["TEACHER", 9902, "qa-teacher-trend", "成绩录入", 3],
  ["COUNSELOR", 9903, "qa-counselor-trend", "班级成绩", 3],
  ["STUDENT", 9904, "qa-student-trend", "我的成绩", 1],
]
const results = []

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
for (const [role, id, username, gradesLabel, courseColumn] of roles) {
  await page.goto("http://127.0.0.1:5198/")
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, { role, id, username })
  await page.reload()
  await page.waitForSelector(`loc=role:button[name='${gradesLabel}']`, { state: "visible", timeout: 10000 })
  const armed = await page.fetch("/api/v1/__qa/long-grade-text", { method: "POST" })
  if (!armed.ok) throw new Error(`${role}: long-text scenario failed to arm`)
  await page.click(`loc=role:button[name='${gradesLabel}']`)
  await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].some(row => row.innerText.includes("面向复杂数据系统的软件工程设计")), undefined, { timeout: 10000 })
  const measurement = await page.evaluate(({ role, courseColumn }) => {
    const root = document.documentElement
    const table = document.querySelector(".grade-record-table")
    const row = table?.querySelector("tbody tr")
    const course = row?.querySelector(`td:nth-child(${courseColumn}) .cell`)
    const term = row?.querySelector(`td:nth-child(${courseColumn + 1}) .cell`)
    const dataCell = cell => cell ? {
      text: cell.innerText.trim(),
      width: cell.clientWidth,
      scrollWidth: cell.scrollWidth,
      overflowX: getComputedStyle(cell).overflowX,
      textOverflow: getComputedStyle(cell).textOverflow,
      whiteSpace: getComputedStyle(cell).whiteSpace,
      title: cell.getAttribute("title"),
    } : null
    return {
      role,
      viewport: { width: innerWidth, height: innerHeight },
      rootWidth: root.scrollWidth,
      tableWidth: table?.clientWidth,
      tableScrollWidth: table?.scrollWidth,
      longNameVisibleInRow: row?.innerText.includes("重点关注样例"),
      course: dataCell(course),
      term: dataCell(term),
    }
  }, { role, courseColumn })
  if (measurement.rootWidth > 1349 || measurement.tableScrollWidth > measurement.tableWidth + 2 || (role !== "STUDENT" && !measurement.longNameVisibleInRow) ||
      measurement.course.scrollWidth <= measurement.course.width || measurement.term.scrollWidth <= measurement.term.width) {
    throw new Error(`${role}: long text did not stay within clipped table cells: ${JSON.stringify(measurement)}`)
  }
  await page.hover(`.grade-record-table tbody tr:first-child td:nth-child(${courseColumn}) .cell`)
  await page.waitForSelector("[role='tooltip']", { state: "visible", timeout: 5000 })
  const courseTooltip = await page.evaluate(() => [...document.querySelectorAll("[role='tooltip']")].map(node => node.innerText).find(text => text.includes("大型分布式应用实践课程")) || "")
  if (!courseTooltip) throw new Error(`${role}: long course label is truncated without a readable tooltip`)
  await page.mouse.move(0, 0)
  await page.hover(`.grade-record-table tbody tr:first-child td:nth-child(${courseColumn + 1}) .cell`)
  await page.waitForFunction(() => [...document.querySelectorAll("[role='tooltip']")].some(node => node.innerText.includes("跨专业联合培养")), undefined, { timeout: 5000 })
  const termTooltip = await page.evaluate(() => [...document.querySelectorAll("[role='tooltip']")].map(node => node.innerText).find(text => text.includes("跨专业联合培养")) || "")
  if (!termTooltip) throw new Error(`${role}: long term label is truncated without a readable tooltip`)
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-grades-long-text-1348x663-2026-12-13.png` })
  results.push({ ...measurement, courseTooltip, termTooltip })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
