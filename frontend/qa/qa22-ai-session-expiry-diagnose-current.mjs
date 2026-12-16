const task = await taskSpace("QA-22 AI session expiry roles")
const page = task.page("p1")
await page.goto("http://127.0.0.1:5199/")
await page.evaluate(() => {
  const username = "synthetic-admin"
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: username, username, realName: "Synthetic ADMIN", role: "ADMIN", mustChangePassword: false }))
})
await page.reload()
await page.waitForTimeout(1200)
console.log(JSON.stringify({
  taskSpaceId: task.spaceId,
  state: await page.evaluate(() => ({
    url: location.href,
    token: localStorage.getItem("token"),
    user: localStorage.getItem("user"),
    nav: [...document.querySelectorAll(".new-nav-item")].map(node => node.innerText.trim()),
    body: document.body.innerText.slice(0, 1200),
    captcha: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth,
  })),
}, null, 2))
console.log((await page.snapshot()).slice(-2000))
