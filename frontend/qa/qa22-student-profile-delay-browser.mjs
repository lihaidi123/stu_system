const spaceName = "QA-22 STUDENT profile delayed loading"
const existing = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existing ? await taskSpace(existing.id) : await taskSpace(spaceName)
const page = task.page("p1")
const baseUrl = "http://127.0.0.1:5198"
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
await page.goto(baseUrl)
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-STUDENT")
  localStorage.setItem("user", JSON.stringify({ id: 9904, username: "qa-student-profile", realName: "合成学生", role: "STUDENT" }))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='合成学生']", { state: "visible", timeout: 10000 })
await page.waitForSelector("css=button.account-profile", { state: "visible", timeout: 10000 })
await page.click("css=button.account-profile")
await page.waitForSelector("css=.profile-layout", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')?.value), undefined, { timeout: 10000 })
const populated = await page.evaluate(() => ({
  heading: document.querySelector("h1")?.innerText,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
if (populated.heading !== "个人中心" || !populated.email || !populated.phone) throw new Error(`STUDENT profile did not load its synthetic profile fields: ${JSON.stringify(populated)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-populated-refresh-2026-12-12.png` })
await page.click("loc=role:button[name='概览']")
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/profile-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "delay" }) })
await page.click("css=button.account-profile")
await page.waitForSelector("css=.profile-loading-state[role='status']", { state: "visible", timeout: 5000 })
const loading = await page.evaluate(() => ({
  status: document.querySelector(".profile-loading-state")?.innerText,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
if (!loading.status?.includes("正在读取个人资料") || loading.email !== "" || loading.phone !== "") throw new Error(`STUDENT profile retained stale fields during delayed load: ${JSON.stringify(loading)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-loading-2026-12-12.png` })
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')?.value) && Boolean(document.querySelector('input[aria-label="手机号"]')?.value), undefined, { timeout: 10000 })
const recovered = await page.evaluate(() => ({
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  loadingVisible: Boolean(document.querySelector(".profile-loading-state")),
  alertVisible: Boolean(document.querySelector(".page-load-error[role='alert']")),
}))
if (recovered.email !== populated.email || recovered.phone !== populated.phone || recovered.loadingVisible || recovered.alertVisible) throw new Error(`STUDENT profile did not recover cleanly: ${JSON.stringify(recovered)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-recovered-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, populated, loading, recovered }, null, 2))
