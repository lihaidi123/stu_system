const spaces = await listTaskSpaces()
console.log(spaces)
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API profile contact save")
if (!entry) throw new Error("Expected profile TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
console.log(await page.snapshot())
console.log(await page.evaluate(() => ({
  text: document.body.innerText.slice(0, 900),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  toasts: [...document.querySelectorAll("[class*=toast]")].map(node => ({ className: node.className, text: node.innerText })),
  profile: document.querySelector(".profile-layout")?.innerText.slice(0, 350),
})))
