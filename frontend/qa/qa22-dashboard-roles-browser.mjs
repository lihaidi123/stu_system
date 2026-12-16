const existingSpace = (await listTaskSpaces()).find(space => space.name === "QA-22 four-role dashboard trend states" && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace("QA-22 four-role dashboard trend states")
const page = task.page("p1")
const baseUrl = "http://127.0.0.1:5198"
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roleData = [
  { role: "ADMIN", id: 9901, expectedFilters: 3, scope: "全域（合成）" },
  { role: "TEACHER", id: 9902, expectedFilters: 3, scope: "授权班级与课程（合成）" },
  { role: "COUNSELOR", id: 9903, expectedFilters: 3, scope: "负责班级（合成）" },
  { role: "STUDENT", id: 9904, expectedFilters: 1, scope: "本人范围（合成）" },
]
const result = []

await page.goto(baseUrl)

for (const item of roleData) {
  await page.evaluate(({ role, id }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username: `qa-${role.toLowerCase()}-trend`, realName: `合成${role}`, role }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, item)
  await page.reload()
  await page.waitForSelector("css=.overview-term-trend", { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => document.querySelectorAll(".overview-term-trend tbody tr").length === 2, undefined, { timeout: 10000 })

  const populated = await page.evaluate(() => ({
    scope: document.querySelector(".overview-updated")?.innerText.split(" · ")[0],
    filters: document.querySelectorAll(".overview-scope-toolbar .el-select").length,
    rows: [...document.querySelectorAll(".overview-term-trend tbody tr")].map(row => row.innerText),
    width: document.documentElement.scrollWidth,
    viewport: { width: innerWidth, height: innerHeight },
  }))
  if (populated.scope !== item.scope) throw new Error(`${item.role}: unexpected scope label ${populated.scope}`)
  if (populated.filters !== item.expectedFilters) throw new Error(`${item.role}: expected ${item.expectedFilters} scope filters, found ${populated.filters}`)
  if (!populated.rows[0].includes("2025-2026 第一学期") || !populated.rows[1].includes("2025-2026 第二学期")) throw new Error(`${item.role}: trend rows are missing or unordered`)
  await page.evaluate(() => document.querySelector(".overview-term-trend").scrollIntoView({ block: "start" }))
  await page.screenshot({ path: `${evidenceDir}/qa22-${item.role.toLowerCase()}-dashboard-trend-populated-2026-12-11.png` })

  await page.fetch("/api/v1/__qa/scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "delay" }) })
  await page.click("loc=role:button[name='刷新概览']")
  await page.waitForSelector("css=.overview-loading-status[role='status']", { state: "visible", timeout: 5000 })
  const loading = await page.evaluate(() => ({
    status: document.querySelector(".overview-loading-status")?.innerText,
    firstMetric: document.querySelector(".metric strong")?.innerText,
    trendRows: document.querySelectorAll(".overview-term-trend tbody tr").length,
  }))
  if (loading.firstMetric !== "—" || loading.trendRows !== 0) throw new Error(`${item.role}: stale dashboard data remained during refresh`)
  await page.screenshot({ path: `${evidenceDir}/qa22-${item.role.toLowerCase()}-dashboard-trend-loading-2026-12-11.png` })
  await page.waitForFunction(() => document.querySelectorAll(".overview-term-trend tbody tr").length === 2, undefined, { timeout: 10000 })

  await page.fetch("/api/v1/__qa/scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "empty" }) })
  await page.click("loc=role:button[name='刷新概览']")
  await page.waitForSelector("text=暂无可用成绩，平均分、GPA 和及格率不计算。", { state: "visible", timeout: 10000 })
  const empty = await page.evaluate(() => ({
    metricValues: [...document.querySelectorAll(".metric strong")].map(node => node.innerText),
    trendEmpty: document.querySelector(".overview-term-trend .el-table__empty-text")?.innerText,
    trendRows: document.querySelectorAll(".overview-term-trend tbody tr").length,
  }))
  if (empty.trendRows !== 0 || !empty.metricValues.every(value => value === "0" || value === "—")) throw new Error(`${item.role}: empty snapshot displays populated trend or invalid metrics`)
  await page.evaluate(() => document.querySelector(".overview-term-trend").scrollIntoView({ block: "start" }))
  await page.screenshot({ path: `${evidenceDir}/qa22-${item.role.toLowerCase()}-dashboard-trend-empty-2026-12-11.png` })

  await page.fetch("/api/v1/__qa/scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "failure" }) })
  await page.click("loc=role:button[name='刷新概览']")
  await page.waitForSelector("css=.overview-load-error[role='alert']", { state: "visible", timeout: 10000 })
  const failed = await page.evaluate(() => ({
    message: document.querySelector(".overview-load-error")?.innerText,
    rows: document.querySelectorAll(".overview-term-trend tbody tr").length,
    metrics: [...document.querySelectorAll(".metric strong")].map(node => node.innerText),
  }))
  if (failed.rows !== 0 || !failed.message.includes("合成概览服务暂时不可用")) throw new Error(`${item.role}: failure state missing alert or retained old trend data`)
  await page.screenshot({ path: `${evidenceDir}/qa22-${item.role.toLowerCase()}-dashboard-trend-failure-2026-12-11.png` })

  await page.focus("body")
  await page.keyboard.press("Control+Home")
  let tabbedToRetry = false
  for (let index = 0; index < 45; index += 1) {
    await page.keyboard.press("Tab")
    tabbedToRetry = await page.evaluate(() => document.activeElement === document.querySelector(".overview-load-error button"))
    if (tabbedToRetry) break
  }
  if (!tabbedToRetry) throw new Error(`${item.role}: keyboard traversal did not reach overview retry`)
  const focus = await page.evaluate(() => ({
    text: document.activeElement.innerText.trim(),
    outline: getComputedStyle(document.activeElement).outline,
    outlineOffset: getComputedStyle(document.activeElement).outlineOffset,
  }))
  if (!focus.outline.includes("solid 2px")) throw new Error(`${item.role}: retry focus is not visibly outlined (${focus.outline})`)
  await page.screenshot({ path: `${evidenceDir}/qa22-${item.role.toLowerCase()}-dashboard-trend-retry-keyboard-2026-12-11.png` })
  await page.keyboard.press("Enter")
  await page.waitForSelector("css=.overview-load-error[role='alert']", { state: "hidden", timeout: 10000 })
  await page.waitForFunction(() => document.querySelectorAll(".overview-term-trend tbody tr").length === 2, undefined, { timeout: 10000 })
  await page.evaluate(() => document.querySelector(".overview-term-trend").scrollIntoView({ block: "start" }))
  await page.screenshot({ path: `${evidenceDir}/qa22-${item.role.toLowerCase()}-dashboard-trend-recovered-2026-12-11.png` })
  result.push({ role: item.role, populated, loading, empty, failed, focus })
}

console.log(JSON.stringify({ taskSpaceId: task.spaceId, result }, null, 2))
