const found = (await listTaskSpaces()).find(space => space.name === "QA-22 ADMIN account-list expiry" && space.ownership === "agent")
if (!found) throw new Error("Expected account-expiry TaskSpace missing")
const task = await taskSpace(found.id)
const page = task.page("p1")
console.log(JSON.stringify({
  taskSpaceId: task.spaceId,
  state: await page.evaluate(() => ({
    url: location.href,
    user: localStorage.getItem("user"),
    token: localStorage.getItem("token"),
    body: document.body.innerText.slice(-1100),
    accounts: [...document.querySelectorAll(".account-table-scroll tbody tr")].map(row => row.innerText),
    alert: [...document.querySelectorAll("[role=alert]")].map(n => n.innerText),
    captcha: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth,
    captchaSrc: document.querySelector('img[alt="登录验证码图片"]')?.src?.slice(0, 50),
  })),
}, null, 2))
