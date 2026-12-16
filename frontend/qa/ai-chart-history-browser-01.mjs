const task = await taskSpace("AI chart history synthetic role-state review")
const page = task.page("p1")
const roles = [
  { role: "ADMIN", menu: 6 },
  { role: "TEACHER", menu: 4 },
  { role: "COUNSELOR", menu: 4 },
  { role: "STUDENT", menu: 3 },
]
const base = "http://127.0.0.1:5199/"

for (const item of roles) {
  await page.goto(base)
  await page.evaluate((role) => {
    const id = `synthetic-${role.toLowerCase()}`
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({
      id, username: id, realName: `Synthetic ${role}`, role, mustChangePassword: false,
    }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, item.role)
  await page.reload({ waitUntil: "domcontentloaded" })
  await page.waitForTimeout(350)
  await page.click(`button.new-nav-item:nth-child(${item.menu})`)
  await page.waitForSelector(".assistant-chart-history-placeholder", { timeout: 8000 })
  const placeholder = await page.evaluate(() => ({
    role: JSON.parse(localStorage.getItem("user") || "{}").role,
    scope: document.querySelector(".assistant-permission")?.innerText || "",
    placeholder: document.querySelector(".assistant-chart-history-placeholder")?.innerText || "",
  }))
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/ai-chat/synthetic-${item.role.toLowerCase()}-chart-history-01.png` })

  await page.click(".assistant-chart-history-placeholder button")
  await page.waitForSelector(".assistant-chart-history-placeholder [role=alert]", { timeout: 5000 })
  const failure = await page.evaluate(() => document.querySelector(".assistant-chart-history-placeholder")?.innerText || "")
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/ai-chat/synthetic-${item.role.toLowerCase()}-chart-failure-01.png` })

  await page.click(".assistant-chart-history-placeholder button")
  await page.waitForSelector(".assistant-chart-card", { timeout: 8000 })
  await page.waitForSelector(".assistant-chart-card table tbody tr", { timeout: 5000 })
  await page.evaluate(() => {
    document.querySelector('.assistant-chart-card button[aria-label="刷新图表数据"]')?.focus()
  })
  const rendered = await page.evaluate(() => {
    const button = document.querySelector('.assistant-chart-card button[aria-label="刷新图表数据"]')
    const style = button ? getComputedStyle(button) : null
    return {
      title: document.querySelector(".assistant-chart-card h3")?.innerText || "",
      scope: document.querySelector(".assistant-chart-heading")?.innerText || "",
      chartCanvas: Boolean(document.querySelector('.assistant-chart-canvas[role="img"]')),
      tableRows: document.querySelectorAll(".assistant-chart-table tbody tr").length,
      focus: style ? `${style.outlineWidth} ${style.outlineStyle}` : "missing",
      documentWidth: document.documentElement.scrollWidth,
      viewportWidth: window.innerWidth,
    }
  })
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/ai-chat/synthetic-${item.role.toLowerCase()}-chart-recovered-focus-01.png` })
  console.log({ role: item.role, placeholder, failure, rendered })
}

const apiSummary = await (await fetch("http://127.0.0.1:8188/qa/summary")).json()
console.log({ taskSpaceId: task.spaceId, apiSummary })
