const task = await taskSpace(33)
const page = task.page("p1")
const summary = await fetch("http://127.0.0.1:8188/qa/summary").then(response => response.json())
const state = await page.evaluate(() => ({
  url: location.href,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  token: localStorage.getItem("token"),
  body: document.body.innerText.slice(0, 1800),
  alerts: [...document.querySelectorAll('[role="alert"]')].map(node => node.innerText),
  loginVisible: Boolean(document.querySelector('input[aria-label="用户名或学号 / 工号"]')),
  aiVisible: Boolean(document.querySelector(".assistant-layout")),
  activeNav: [...document.querySelectorAll(".new-nav-item")].find(node => node.classList.contains("active"))?.innerText,
}))
console.log(JSON.stringify({ summary, state }, null, 2))
console.log((await page.snapshot()).slice(0, 1500))
