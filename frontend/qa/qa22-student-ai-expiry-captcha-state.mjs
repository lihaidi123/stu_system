const task = await taskSpace(33)
const page = task.page("p1")
const response = await page.fetch("/api/v1/auth/captcha")
console.log(JSON.stringify({ responseStatus: response.status, body: response.body.slice(0, 600), dom: await page.evaluate(() => ({
  images: [...document.images].map(image => ({ alt: image.alt, src: image.src.slice(0, 70), naturalWidth: image.naturalWidth })),
  alerts: [...document.querySelectorAll('[role="alert"]')].map(node => node.innerText),
  text: document.body.innerText,
})) }, null, 2))
