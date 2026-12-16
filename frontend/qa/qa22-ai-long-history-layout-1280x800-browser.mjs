const task = await taskSpace("QA-22 AI long history 1280x800")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [["ADMIN", 6], ["TEACHER", 4], ["COUNSELOR", 4], ["STUDENT", 3]]
const results = []

for (const [role, menuIndex] of roles) {
  await page.goto("http://127.0.0.1:5199/")
  await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1280, height: 800, deviceScaleFactor: 1, mobile: false })
  await page.evaluate(roleName => {
    const username = `synthetic-${roleName.toLowerCase()}`
    localStorage.setItem("token", `synthetic-${roleName}`)
    localStorage.setItem("user", JSON.stringify({ id: username, username, realName: `Synthetic ${roleName}`, role: roleName, mustChangePassword: false }))
  }, role)
  await page.reload()
  await page.waitForSelector(".new-nav-item", { state: "visible", timeout: 10000 })
  const armed = await fetch("http://127.0.0.1:8188/qa/long-chart-history-text", { method: "POST" })
  if (!armed.ok) throw new Error(`${role}: failed to arm long text fixture`)
  await page.click(`button.new-nav-item:nth-child(${menuIndex})`)
  await page.waitForSelector(".assistant-chart-history-placeholder", { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => document.querySelectorAll(".assistant-session-row").length === 1, undefined, { timeout: 10000 })
  await page.click(".assistant-chart-history-placeholder button")
  await page.waitForFunction(() => Boolean(document.querySelector(".assistant-chart-card")) || Boolean(document.querySelector(".assistant-chart-history-placeholder [role='alert']")), undefined, { timeout: 10000 })
  if (!await page.evaluate(() => Boolean(document.querySelector(".assistant-chart-card")))) {
    await page.click(".assistant-chart-history-placeholder button")
    await page.waitForSelector(".assistant-chart-card", { state: "visible", timeout: 10000 })
  }
  const state = await page.evaluate(() => {
    const root = document.documentElement
    const layout = document.querySelector(".assistant-layout")
    const thread = document.querySelector(".assistant-thread")
    const title = document.querySelector(".assistant-thread-top > span")
    const tools = document.querySelector(".assistant-thread-tools")
    const chartCard = document.querySelector(".assistant-chart-card")
    const actions = [...document.querySelectorAll(".assistant-chart-actions button")]
    const toolbarButtons = [...document.querySelectorAll(".assistant-thread-tools button")]
    const box = node => node?.getBoundingClientRect()
    return {
      viewport: { width: innerWidth, height: innerHeight }, rootWidth: root.scrollWidth,
      layoutWidth: layout?.clientWidth, layoutScroll: layout?.scrollWidth,
      threadWidth: thread?.clientWidth, threadScroll: thread?.scrollWidth,
      titleWidth: title?.clientWidth, titleScroll: title?.scrollWidth, titleOverflow: getComputedStyle(title).textOverflow,
      toolbarRight: box(tools)?.right, threadRight: box(thread)?.right,
      toolbarButtons: toolbarButtons.map(button => ({ label: button.getAttribute("aria-label") || button.textContent?.trim(), left: box(button).left, right: box(button).right, display: getComputedStyle(button).display, visibility: getComputedStyle(button).visibility })),
      toolbarButtonsVisible: toolbarButtons.length > 0 && toolbarButtons.every(button => box(button).left >= box(tools).left && box(button).right <= box(tools).right && box(button).left >= 0 && box(button).right <= innerWidth),
      chartWidth: chartCard?.clientWidth, chartScroll: chartCard?.scrollWidth,
      tableWidth: document.querySelector(".assistant-chart-table-wrap")?.clientWidth,
      tableScroll: document.querySelector(".assistant-chart-table-wrap")?.scrollWidth,
      tableLocallyScrollable: (document.querySelector(".assistant-chart-table-wrap")?.scrollWidth || 0) > (document.querySelector(".assistant-chart-table-wrap")?.clientWidth || 0),
    }
  })
  if (state.rootWidth > state.viewport.width + 1 || state.layoutScroll > state.layoutWidth + 2 || state.threadScroll > state.threadWidth + 2 ||
      state.titleOverflow !== "ellipsis" || state.toolbarRight > state.threadRight || !state.toolbarButtonsVisible ||
      state.chartScroll > state.chartWidth + 2 || !state.tableLocallyScrollable) {
    throw new Error(`${role} long AI layout overflow at 1280x800: ${JSON.stringify(state)}`)
  }
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-ai-long-history-layout-1280x800-2026-12-14.png` })
  results.push({ role, state })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
