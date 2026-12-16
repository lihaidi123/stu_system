const spaceName = "QA-22 TEACHER profile delayed loading"
const existing = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existing ? await taskSpace(existing.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-TEACHER")
  localStorage.setItem("user", JSON.stringify({ id: 9902, username: "qa-teacher-profile-loading", realName: "合成教师", role: "TEACHER" }))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='合成教师']", { state: "visible", timeout: 10000 })
await page.click("css=button.account-profile")
await page.waitForSelector("css=.profile-layout", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')?.value) && Boolean(document.querySelector('input[aria-label="手机号"]')?.value), undefined, { timeout: 10000 })
const populated = await page.evaluate(() => ({
  heading: document.querySelector("h1")?.innerText,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
}))
if (populated.heading !== "个人中心" || !populated.email || !populated.phone) throw new Error(`TEACHER profile did not load: ${JSON.stringify(populated)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-populated-refresh-2026-12-12.png` })
await page.click("loc=role:button[name='概览']")
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/profile-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "delay" }) })
await page.click("css=button.account-profile")
await page.waitForSelector("css=.profile-loading-state[role='status']", { state: "visible", timeout: 5000 })
const loading = await page.evaluate(() => {
  const grid = document.querySelector(".profile-layout").getBoundingClientRect()
  const status = document.querySelector(".profile-loading-state").getBoundingClientRect()
  const panels = [...document.querySelectorAll(".profile-layout > .profile-panel")].map(node => node.getBoundingClientRect())
  return {
    statusWidth: status.width,
    gridWidth: grid.width,
    statusLeft: status.left,
    gridLeft: grid.left,
    panelTops: panels.map(rect => rect.top),
    panelLefts: panels.map(rect => rect.left),
    email: document.querySelector('input[aria-label="邮箱"]')?.value,
    phone: document.querySelector('input[aria-label="手机号"]')?.value,
    viewport: { width: innerWidth, height: innerHeight },
    documentWidth: document.documentElement.scrollWidth,
  }
})
if (loading.statusWidth < loading.gridWidth - 3 || Math.abs(loading.statusLeft - loading.gridLeft) > 2 || Math.abs(loading.panelTops[0] - loading.panelTops[1]) > 2 || loading.email !== "" || loading.phone !== "") throw new Error(`TEACHER profile loading state mismatch: ${JSON.stringify(loading)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-loading-2026-12-12.png` })
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')?.value) && Boolean(document.querySelector('input[aria-label="手机号"]')?.value), undefined, { timeout: 10000 })
const recovered = await page.evaluate(() => ({
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  loading: Boolean(document.querySelector(".profile-loading-state")),
  alert: Boolean(document.querySelector(".page-load-error[role='alert']")),
}))
if (recovered.email !== populated.email || recovered.phone !== populated.phone || recovered.loading || recovered.alert) throw new Error(`TEACHER profile recovery mismatch: ${JSON.stringify(recovered)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-recovered-loading-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId:task.spaceId, populated, loading, recovered }, null, 2))
