const task = await taskSpace("QA-22 four-role desktop layout audit")
const page = task.page("p1")
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
const roles = [
  ["ADMIN", 9901, "qa-admin-trend", "成绩管理"],
  ["TEACHER", 9902, "qa-teacher-trend", "成绩录入"],
  ["COUNSELOR", 9903, "qa-counselor-trend", "班级成绩"],
  ["STUDENT", 9904, "qa-student-trend", "我的成绩"],
]
const results = []

for (const [role, id, username, gradesLabel] of roles) {
  await page.goto("http://127.0.0.1:5198/")
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, { role, id, username })
  await page.reload()
  await page.waitForSelector(`loc=role:button[name='${gradesLabel}']`, { state: "visible", timeout: 10000 })
  await page.click(`loc=role:button[name='${gradesLabel}']`)
  await page.waitForFunction(() => !document.querySelector(".grade-loading-state[role='status']"), undefined, { timeout: 10000 })
  const grades = await page.evaluate(() => {
    const table = document.querySelector(".grade-record-table")
    const root = document.documentElement
    const scrolls = [...document.querySelectorAll(".new-content, .table-panel, .el-table__body-wrapper")].map(node => ({
      cls: String(node.className).slice(0, 70), client: node.clientWidth, scroll: node.scrollWidth,
      overflowX: getComputedStyle(node).overflowX,
    }))
    return {
      title: document.querySelector(".page-heading h1")?.innerText,
      rootWidth: root.scrollWidth,
      viewportWidth: innerWidth,
      tableClientWidth: table?.clientWidth,
      tableScrollWidth: table?.scrollWidth,
      horizontalScroller: [...document.querySelectorAll(".grade-record-table *")].some(node => node.scrollWidth > node.clientWidth + 2 && ["auto", "scroll"].includes(getComputedStyle(node).overflowX)),
      scrolls,
    }
  })
  if (grades.rootWidth > grades.viewportWidth + 1) throw new Error(`${role} grades caused page horizontal overflow: ${JSON.stringify(grades)}`)
  const tableNode = await page.evaluate(() => {
    const table = document.querySelector(".grade-record-table")
    table?.scrollIntoView({ block: "center" })
  })
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-${role.toLowerCase()}-grades-layout-1348x663-2026-12-13.png` })

  await page.click("css=button.account-profile")
  await page.waitForSelector(".profile-layout", { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')), undefined, { timeout: 10000 })
  const profile = await page.evaluate(() => ({
    rootWidth: document.documentElement.scrollWidth,
    viewportWidth: innerWidth,
    layoutWidth: document.querySelector(".profile-layout")?.clientWidth,
    layoutScrollWidth: document.querySelector(".profile-layout")?.scrollWidth,
    panels: [...document.querySelectorAll(".profile-layout > .profile-panel")].map(node => ({ width: node.clientWidth, right: node.getBoundingClientRect().right })),
    farthestRight: Math.max(...[...document.querySelectorAll(".profile-layout *")].map(node => node.getBoundingClientRect().right)),
  }))
  if (profile.rootWidth > profile.viewportWidth + 1 || profile.farthestRight > profile.viewportWidth + 1) throw new Error(`${role} profile caused page horizontal overflow: ${JSON.stringify(profile)}`)
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-${role.toLowerCase()}-profile-layout-1348x663-2026-12-13.png` })
  results.push({ role, grades, profile })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
