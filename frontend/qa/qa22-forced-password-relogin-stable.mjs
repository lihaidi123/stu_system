const task = await taskSpace(4)
const page = task.page("p1")
await page.waitForFunction(() => document.querySelectorAll(".overview-term-trend tbody tr").length === 2 && document.querySelector(".metric strong")?.innerText !== "—", undefined, { timeout: 10000 })
const stable = await page.evaluate(() => ({
  token: localStorage.getItem("token"),
  user: JSON.parse(localStorage.getItem("user") || "null"),
  forcedForm: Boolean(document.querySelector(".forced-password-form")),
  heading: document.querySelector("h1")?.innerText,
  trendRows: [...document.querySelectorAll(".overview-term-trend tbody tr")].map(row => row.innerText),
  metrics: [...document.querySelectorAll(".metric strong")].map(node => node.innerText),
  width: document.documentElement.scrollWidth,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (stable.token !== "synthetic-TEACHER" || stable.user?.role !== "TEACHER" || stable.forcedForm || stable.trendRows.length !== 2) throw new Error(`Re-login workspace not stable: ${JSON.stringify(stable)}`)
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-forced-password-relogin-new-password-2026-12-12.png" })
console.log(JSON.stringify(stable, null, 2))
