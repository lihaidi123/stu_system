const task = await taskSpace("QA-22 COUNSELOR profile avatar read failure")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-COUNSELOR")
  localStorage.setItem("user", JSON.stringify({ id: 9903, username: "qa-counselor-avatar", realName: "合成辅导员", role: "COUNSELOR" }))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='合成辅导员']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/counselor-avatar-failure", { method: "POST" })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 10000 })
await page.waitForSelector("text=头像暂时无法读取，已显示默认头像", { state: "visible", timeout: 10000 })
const result = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  token: localStorage.getItem("token"),
  name: document.querySelector(".profile-identity strong")?.innerText,
  username: document.querySelector('input[aria-label="用户名"]')?.value,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  defaultAvatar: Boolean(document.querySelector(".profile-identity .user-avatar.large")),
  imageAvatar: Boolean(document.querySelector('img[alt="当前头像"]')),
  genericProfileError: Boolean(document.querySelector(".profile-layout .page-load-error[role='alert']")),
  warning: [...document.querySelectorAll(".toast-card")].map(node => node.innerText).find(text => text.includes("头像暂时无法读取")) || "",
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
if (result.role !== "COUNSELOR" || result.token !== "synthetic-COUNSELOR" || result.name !== "合成辅导员" ||
    result.email !== "counselor@example.test" || result.phone !== "13800000003" || !result.defaultAvatar ||
    result.imageAvatar || result.genericProfileError || !result.warning.includes("已显示默认头像")) {
  throw new Error(`COUNSELOR avatar read failure did not preserve profile identity: ${JSON.stringify(result)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-avatar-read-failure-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, result }, null, 2))
