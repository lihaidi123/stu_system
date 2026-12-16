const space = await taskSpace(1);
const page = space.page("p1");
const info = await page.evaluate(() => [...document.querySelectorAll('.assistant-composer-tools *')].map(node => ({
  tag: node.tagName,
  role: node.getAttribute('role'),
  cls: String(node.className || ''),
  aria: node.getAttribute('aria-checked'),
  label: node.getAttribute('aria-label'),
  text: node.textContent?.trim(),
  box: node.getBoundingClientRect().toJSON(),
})).filter(item => item.box.width || item.box.height));
console.log(info);
