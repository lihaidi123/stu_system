const task = await taskSpace("captcha login visual verification");
const page = task.page("p1");
const output = "D:/ProjectsX/stu_system/docs/evidence/captcha";

async function setViewport(width, height) {
  await page.cdp("Emulation.setDeviceMetricsOverride", { width, height, deviceScaleFactor: 1, mobile: false });
}

async function measure() {
  return page.evaluate(() => ({
    viewportWidth: document.documentElement.clientWidth,
    documentWidth: document.documentElement.scrollWidth,
    horizontalOverflow: document.documentElement.scrollWidth > document.documentElement.clientWidth,
    captchaImageWidth: document.querySelector(".captcha-refresh img")?.naturalWidth || 0,
    alert: document.querySelector('[role="alert"]')?.textContent?.trim() || "",
    passwordCleared: document.querySelector('input[autocomplete="current-password"]')?.value === "",
    captchaCleared: document.querySelector("#login-captcha-answer")?.value === "",
  }));
}

async function captureRedacted(name, width, height) {
  const metrics = await measure();
  await page.evaluate(() => {
    const image = document.querySelector(".captcha-refresh img");
    if (image) image.style.visibility = "hidden";
  });
  await page.screenshot({ path: `${output}/${name}.png`, fullPage: true });
  await page.evaluate(() => {
    const image = document.querySelector(".captcha-refresh img");
    if (image) image.style.visibility = "";
  });
  return { name, width, height, ...metrics, captchaImageRedacted: true };
}

await page.goto("http://127.0.0.1:5175/", { waitUntil: "load" });
await page.waitForFunction(() => !!document.querySelector(".captcha-refresh img")?.naturalWidth, undefined, { timeout: 15000 });
await setViewport(1440, 900);
const results = [await captureRedacted("login-redacted-1440x900", 1440, 900)];

const initialImage = await page.evaluate(() => document.querySelector(".captcha-refresh img").src);
await page.click(".captcha-refresh", { label: "refresh captcha image" });
await page.waitForFunction((previous) => document.querySelector(".captcha-refresh img")?.src !== previous, initialImage, { timeout: 10000 });

await page.fill('input[autocomplete="username"]', "captcha-probe");
const dummyPassword = (await import("node:crypto")).randomUUID();
await page.fill('input[autocomplete="current-password"]', dummyPassword);
await page.fill("#login-captcha-answer", "XXXXX");
const submittedImage = await page.evaluate(() => document.querySelector(".captcha-refresh img").src);
await page.click(".login-submit", { label: "submit invalid captcha" });
await page.waitForFunction((previous) => {
  const message = document.querySelector('[role="alert"]')?.textContent || "";
  const image = document.querySelector(".captcha-refresh img")?.src || "";
  return message.includes("验证码错误或已失效") && image !== previous;
}, submittedImage, { timeout: 15000 });
results.push(await captureRedacted("invalid-captcha-redacted-1440x900", 1440, 900));

await setViewport(1440, 900);
await page.focus('input[autocomplete="username"]');
const focus = [];
for (let i = 0; i < 5; i++) {
  focus.push(await page.evaluate(() => ({
    tag: document.activeElement?.tagName || "",
    label: document.activeElement?.getAttribute("aria-label") || document.activeElement?.innerText?.trim() || "",
    visible: document.activeElement?.matches(":focus-visible") || false,
  })));
  await page.keyboard.press("Tab");
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, page: page.label, results, focus }, null, 2));
await task.finish({ keep: [] });
