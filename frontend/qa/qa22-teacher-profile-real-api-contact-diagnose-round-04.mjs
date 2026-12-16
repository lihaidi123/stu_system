const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API profile contact save")
const task = await taskSpace(entry.id)
const page = task.page("p1")
console.log(await page.evaluate(() => ({
  accountProfile: [...document.querySelectorAll("button.account-profile")].map(node => ({ text: node.innerText, visible: node.getBoundingClientRect().width > 0, cls: node.className })),
  profileNav: [...document.querySelectorAll(".new-nav-item")].map(node => ({ text: node.innerText, cls: node.className })),
  avatar: document.querySelector('button[aria-label="账户头像菜单"]')?.outerHTML,
})))
