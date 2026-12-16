const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API profile contact save")
if (!entry) throw new Error("Expected profile TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
console.log(await page.snapshot())
console.log(await page.evaluate(() => ({
  url: location.href,
  body: document.body.innerText.slice(0, 700),
  profile: Boolean(document.querySelector(".profile-layout")),
  user: localStorage.getItem("user"),
  tokenPresent: Boolean(localStorage.getItem("token")),
})))
