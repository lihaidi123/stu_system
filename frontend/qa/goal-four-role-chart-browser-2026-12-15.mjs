const task = await taskSpace("四角色 AI 图表绘制验收")
const page = task.page("p1")
const roles = [
  { role: "ADMIN", menu: 6, scope: "管理员当前管理范围", chartScope: "管理员可见范围" },
  { role: "TEACHER", menu: 4, scope: "教师仅限授权班级与课程的交集", chartScope: "授权班级与课程交集" },
  { role: "COUNSELOR", menu: 4, scope: "辅导员仅限负责班级", chartScope: "负责班级" },
  { role: "STUDENT", menu: 3, scope: "学生仅查询本人", chartScope: "本人" },
]

for (const item of roles) {
  await page.goto("http://127.0.0.1:5213/")
  await page.evaluate(role => {
    const id = `synthetic-${role.toLowerCase()}`
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username: id, realName: `Synthetic ${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, item.role)
  await page.reload({ waitUntil: "domcontentloaded" })
  await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  await page.waitForTimeout(300)
  await page.click(`button.new-nav-item:nth-child(${item.menu})`)
  await page.waitForSelector(".assistant-chart-history-placeholder button", { timeout: 8000 })
  const initial = await page.evaluate(() => ({
    role: JSON.parse(localStorage.getItem("user") || "{}").role,
    placeholder: document.querySelector(".assistant-chart-history-placeholder")?.innerText || "",
  }))
  if (initial.role !== item.role || !initial.placeholder.includes("重新查询图表")) throw new Error(`role/chart placeholder mismatch: ${JSON.stringify(initial)}`)
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/ai-chat/goal-${item.role.toLowerCase()}-chart-initial-2026-12-15.png` })

  await page.click(".assistant-chart-history-placeholder button")
  await page.waitForSelector('.assistant-chart-history-placeholder [role="alert"]', { timeout: 5000 })
  const failure = await page.evaluate(() => ({
    message: document.querySelector('.assistant-chart-history-placeholder [role="alert"]')?.innerText || "",
    retryVisible: Boolean(document.querySelector(".assistant-chart-history-placeholder button")),
    chartCount: document.querySelectorAll(".assistant-chart-card").length,
  }))
  if (!failure.message.includes("Synthetic 图表服务暂时不可用") || !failure.retryVisible || failure.chartCount !== 0)
    throw new Error(`failure state mismatch: ${JSON.stringify(failure)}`)
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/ai-chat/goal-${item.role.toLowerCase()}-chart-failure-2026-12-15.png` })

  await page.click(".assistant-chart-history-placeholder button")
  await page.waitForSelector(".assistant-chart-card", { timeout: 8000 })
  await page.waitForSelector(".assistant-chart-card table tbody tr", { timeout: 5000 })
  const rendered = await page.evaluate(() => ({
    heading: document.querySelector(".assistant-chart-heading")?.innerText || "",
    canvas: Boolean(document.querySelector('.assistant-chart-canvas[role="img"]')),
    rows: document.querySelectorAll(".assistant-chart-table tbody tr").length,
    width: document.documentElement.scrollWidth,
    viewport: innerWidth,
  }))
  if (!rendered.canvas || rendered.rows !== 2 || rendered.width !== rendered.viewport || !rendered.heading.includes(item.chartScope))
    throw new Error(`rendered chart mismatch: ${JSON.stringify(rendered)}`)
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/ai-chat/goal-${item.role.toLowerCase()}-chart-rendered-2026-12-15.png` })
  console.log({ role: item.role, initial, failure, rendered })
}

console.log({ taskSpaceId: task.spaceId, apiSummary: await (await fetch("http://127.0.0.1:8188/qa/summary")).json() })
