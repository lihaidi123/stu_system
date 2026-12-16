const space = await taskSpace(1);
const page = space.page("p1");
const receipt = await page.click(".el-switch__core", { label: "Toggle chart generation" });
const state = await page.evaluate(() => ({
  inputs: [...document.querySelectorAll('.assistant-composer-tools input')].map(node => ({ type: node.type, checked: node.checked, disabled: node.disabled, cls: node.className })),
  switchText: document.querySelector('.el-switch__core')?.textContent?.trim(),
  cls: document.querySelector('.el-switch')?.className,
}));
console.log({ receipt, state });
console.log(await page.snapshot());
