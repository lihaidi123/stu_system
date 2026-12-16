const task = await taskSpace(6)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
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
    status: { left: status.left, right: status.right, top: status.top, bottom: status.bottom, width: status.width },
    grid: { left: grid.left, right: grid.right, width: grid.width },
    panelTops: panels.map(rect => rect.top),
    panelLefts: panels.map(rect => rect.left),
    email: document.querySelector('input[aria-label="邮箱"]')?.value,
    phone: document.querySelector('input[aria-label="手机号"]')?.value,
    documentWidth: document.documentElement.scrollWidth,
    viewport: { width: innerWidth, height: innerHeight },
  }
})
if (loading.status.left > loading.grid.left + 2 || loading.status.right < loading.grid.right - 2 || Math.abs(loading.panelTops[0] - loading.panelTops[1]) > 2 || loading.email !== "" || loading.phone !== "") throw new Error(`Profile loading layout still shifts panels: ${JSON.stringify(loading)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-loading-2026-12-12.png` })
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')?.value), undefined, { timeout: 10000 })
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-recovered-2026-12-12.png` })
await page.click("loc=role:button[name='概览']")
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/profile-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "failure" }) })
await page.click("css=button.account-profile")
await page.waitForSelector("css=.profile-layout > .page-load-error[role='alert']", { state: "visible", timeout: 10000 })
const failure = await page.evaluate(() => {
  const grid = document.querySelector(".profile-layout").getBoundingClientRect()
  const alert = document.querySelector(".profile-layout > .page-load-error").getBoundingClientRect()
  const panels = [...document.querySelectorAll(".profile-layout > .profile-panel")].map(node => node.getBoundingClientRect())
  return {
    message: document.querySelector(".page-load-error")?.innerText,
    alert: { left: alert.left, right: alert.right, width: alert.width },
    grid: { left: grid.left, right: grid.right, width: grid.width },
    panelTops: panels.map(rect => rect.top),
    panelLefts: panels.map(rect => rect.left),
    email: document.querySelector('input[aria-label="邮箱"]')?.value,
  }
})
if (!failure.message.includes("合成个人资料暂时无法读取") || failure.alert.left > failure.grid.left + 2 || failure.alert.right < failure.grid.right - 2 || Math.abs(failure.panelTops[0] - failure.panelTops[1]) > 2 || failure.email !== "") throw new Error(`Profile failure layout or clearing did not match: ${JSON.stringify(failure)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-failure-layout-2026-12-12.png` })
await page.click("loc=role:button[name='重试']")
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')?.value), undefined, { timeout: 10000 })
const recovered = await page.evaluate(() => ({
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  loading: Boolean(document.querySelector(".profile-loading-state")),
  alert: Boolean(document.querySelector(".page-load-error[role='alert']")),
}))
if (recovered.email !== "counselor@example.test" || recovered.loading || recovered.alert) throw new Error(`Profile retry did not recover: ${JSON.stringify(recovered)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-retry-recovered-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId:task.spaceId, loading, failure, recovered }, null, 2))
