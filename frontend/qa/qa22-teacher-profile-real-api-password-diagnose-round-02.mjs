const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API password rotation")
if (!entry) throw new Error("Expected password rotation TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
console.log(await page.snapshot())
console.log(await page.evaluate(() => ({
  body: document.body.innerText.slice(0, 900),
  url: location.href,
  tokenPresent: Boolean(localStorage.getItem("token")),
  user: localStorage.getItem("user"),
  fields: [...document.querySelectorAll("input")].map(input => ({ label: input.getAttribute("aria-label"), type: input.type, filled: Boolean(input.value), disabled: input.disabled })),
  notices: [...document.querySelectorAll(".toast-card")].map(node => node.innerText),
})))
