const spaces = await listTaskSpaces()
console.log(spaces)
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API password rotation")
if (!entry) throw new Error("Password rotation TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
console.log(await page.snapshot())
console.log(await page.evaluate(() => ({
  body: document.body.innerText.slice(0, 600),
  tokenPresent: Boolean(localStorage.getItem("token")),
  user: localStorage.getItem("user"),
  alerts: [...document.querySelectorAll("[role=alert]")].map(node => node.innerText),
})))
