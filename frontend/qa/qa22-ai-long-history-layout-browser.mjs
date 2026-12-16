const task = await taskSpace(48)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  ["ADMIN", 6], ["TEACHER", 4], ["COUNSELOR", 4], ["STUDENT", 3],
]
const results = []
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })

for (const [role, menuIndex] of roles) {
  await page.goto("http://127.0.0.1:5199/")
  await page.evaluate(role => {
    const id = `synthetic-${role.toLowerCase()}`
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username: id, realName: `Synthetic ${role}`, role, mustChangePassword: false }))
  }, role)
  await page.reload()
  await page.waitForSelector(".new-nav-item", { state: "visible", timeout: 10000 })
  const armed = await fetch("http://127.0.0.1:8188/qa/long-chart-history-text", { method: "POST" })
  if (!armed.ok) throw new Error(`${role}: failed to arm long AI history text`)
  await page.click(`button.new-nav-item:nth-child(${menuIndex})`)
  await page.waitForSelector(".assistant-chart-history-placeholder", { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => document.querySelectorAll(".assistant-session-row").length === 1, undefined, { timeout: 10000 })
  const failedChart = await page.evaluate(() => ({
    title: document.querySelector(".assistant-session-select strong")?.innerText,
    titleRect: document.querySelector(".assistant-session-select")?.getBoundingClientRect().toJSON(),
    layout: document.querySelector(".assistant-layout")?.getBoundingClientRect().toJSON(),
    rootWidth: document.documentElement.scrollWidth,
    viewportWidth: innerWidth,
    failureText: document.querySelector(".assistant-chart-history-placeholder")?.innerText,
  }))
  if (!failedChart.title || failedChart.title.length < 60 || failedChart.rootWidth > failedChart.viewportWidth + 1) {
    throw new Error(`${role}: long session title overflowed or was missing: ${JSON.stringify(failedChart)}`)
  }
  await page.click(".assistant-chart-history-placeholder button")
  const recovered = await page.waitForFunction(() => Boolean(document.querySelector(".assistant-chart-card")) || Boolean(document.querySelector(".assistant-chart-history-placeholder [role='alert']")), undefined, { timeout: 10000 })
  const result = await page.evaluate(() => ({ chart: Boolean(document.querySelector(".assistant-chart-card")), error: document.querySelector(".assistant-chart-history-placeholder [role='alert']")?.innerText || "" }))
  if (!result.chart && result.error) {
    await page.click(".assistant-chart-history-placeholder button")
    await page.waitForSelector(".assistant-chart-card", { state: "visible", timeout: 10000 })
  } else {
    await page.waitForSelector(".assistant-chart-card", { state: "visible", timeout: 10000 })
  }
  const chart = await page.evaluate(() => {
    const root = document.documentElement
    const layout = document.querySelector(".assistant-layout")
    const thread = document.querySelector(".assistant-thread")
    const article = [...document.querySelectorAll(".assistant-message")].find(node => node.innerText.includes("当前可见范围"))
    const chartCard = document.querySelector(".assistant-chart-card")
    const heading = document.querySelector(".assistant-chart-heading")
    const threadTop = document.querySelector(".assistant-thread-top")
    const threadTitle = threadTop?.querySelector(":scope > span")
    const threadTools = threadTop?.querySelector(".assistant-thread-tools")
    const tableWrap = document.querySelector(".assistant-chart-table-wrap")
    const cell = tableWrap?.querySelector("tbody th")
    const rect = node => node?.getBoundingClientRect().toJSON()
    return {
      rootWidth: root.scrollWidth,
      viewportWidth: innerWidth,
      layout: rect(layout), layoutClient: layout?.clientWidth, layoutScroll: layout?.scrollWidth,
      thread: rect(thread), threadClient: thread?.clientWidth, threadScroll: thread?.scrollWidth,
      threadTop: rect(threadTop), threadTitle: rect(threadTitle), threadTitleText: threadTitle?.innerText,
      threadTitleWidth: threadTitle?.clientWidth, threadTitleScrollWidth: threadTitle?.scrollWidth,
      threadTitleOverflow: threadTitle ? getComputedStyle(threadTitle).textOverflow : "",
      threadTools: rect(threadTools), threadToolsVisible: [...(threadTools?.querySelectorAll("button") || [])].every(button => { const r = button.getBoundingClientRect(); return r.width > 0 && r.left >= threadTop.getBoundingClientRect().left && r.right <= threadTop.getBoundingClientRect().right }),
      article: rect(article), articleClient: article?.clientWidth, articleScroll: article?.scrollWidth,
      chartCard: rect(chartCard), chartClient: chartCard?.clientWidth, chartScroll: chartCard?.scrollWidth,
      heading: rect(heading), headingScroll: heading?.scrollWidth, headingClient: heading?.clientWidth,
      chartTitle: document.querySelector(".assistant-chart-heading h3")?.innerText,
      scope: document.querySelector(".assistant-chart-heading > div:first-child span")?.innerText,
      actionsVisible: [...(document.querySelector(".assistant-chart-actions")?.querySelectorAll("button") || [])].every(button => {
        const r = button.getBoundingClientRect(); return r.left >= 0 && r.right <= innerWidth && r.width > 0
      }),
      tableWrap: rect(tableWrap), tableClient: tableWrap?.clientWidth, tableScroll: tableWrap?.scrollWidth,
      firstCategory: cell?.innerText,
    }
  })
  if (chart.rootWidth > chart.viewportWidth + 1 || chart.layoutScroll > chart.layoutClient + 2 ||
      chart.threadScroll > chart.threadClient + 2 || chart.articleScroll > chart.articleClient + 2 ||
      chart.chartScroll > chart.chartClient + 2 || !chart.actionsVisible || chart.tableScroll <= chart.tableClient ||
      chart.threadTitleScrollWidth <= chart.threadTitleWidth || chart.threadTitleOverflow !== "ellipsis" || !chart.threadToolsVisible) {
    throw new Error(`${role}: long AI history/chart layout boundary failed: ${JSON.stringify({ failedChart, chart })}`)
  }
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-ai-long-history-layout-1348x663-2026-12-13.png` })
  results.push({ role, failedChart, chart })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
