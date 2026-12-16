const task = await taskSpace(3)
const page = task.page("p1")
const roles = [
  { role: "ADMIN", menu: 6 },
  { role: "TEACHER", menu: 4 },
  { role: "COUNSELOR", menu: 4 },
  { role: "STUDENT", menu: 3 },
]

for (const item of roles) {
  await page.goto("http://127.0.0.1:5199/")
  await page.evaluate((role) => {
    const id = `synthetic-${role.toLowerCase()}`
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({
      id, username: id, realName: `Synthetic ${role}`, role, mustChangePassword: false,
    }))
  }, item.role)
  await page.reload({ waitUntil: "domcontentloaded" })
  await page.waitForTimeout(250)
  await page.click(`button.new-nav-item:nth-child(${item.menu})`)
  await page.waitForSelector(".assistant-chart-history-placeholder button", { timeout: 8000 })
  await page.click(".assistant-chart-history-placeholder button")
  await page.waitForSelector(".assistant-chart-card", { timeout: 8000 })
  await page.evaluate(() => document.activeElement?.blur())

  let focus = null
  for (let index = 0; index < 60; index++) {
    await page.keyboard.press("Tab")
    focus = await page.evaluate(() => {
      const element = document.activeElement
      const style = element ? getComputedStyle(element) : null
      return {
        label: element?.getAttribute("aria-label") || "",
        focusVisible: element?.matches(":focus-visible") || false,
        outline: style ? `${style.outlineWidth} ${style.outlineStyle} ${style.outlineColor}` : "",
        offset: style?.outlineOffset || "",
      }
    })
    if (focus.label === "刷新图表数据") break
  }
  if (!focus || focus.label !== "刷新图表数据" || !focus.focusVisible || !focus.outline.includes("2px solid")) {
    throw new Error(`Keyboard focus failed for ${item.role}: ${JSON.stringify(focus)}`)
  }
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/ai-chat/synthetic-${item.role.toLowerCase()}-chart-recovered-focus-01.png` })
  console.log({ role: item.role, focus })
}

console.log({ taskSpaceId: task.spaceId })
