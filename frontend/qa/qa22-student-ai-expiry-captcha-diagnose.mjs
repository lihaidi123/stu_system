const task = await taskSpace(33)
const page = task.page("p1")
const data = await page.evaluate(() => {
  const image = document.querySelector('img[alt="登录验证码图片"]')
  return {
    image: image?.outerHTML,
    naturalWidth: image?.naturalWidth,
    complete: image?.complete,
    src: image?.src?.slice(0, 60),
    identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
    password: document.querySelector('input[aria-label="密码"]')?.value,
    answer: document.querySelector('input[aria-label="验证码"]')?.value,
  }
})
console.log(JSON.stringify(data, null, 2))
