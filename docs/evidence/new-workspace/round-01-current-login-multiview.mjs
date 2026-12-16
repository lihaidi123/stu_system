const task = await taskSpace(2);
const page = task.page("p1");
await page.goto("http://127.0.0.1:5175/", { waitUntil: "domcontentloaded" });

const viewports = [
  [1440, 900],
  [1280, 800],
  [768, 1024],
];

const results = [];
for (const [width, height] of viewports) {
  await page.cdp("Emulation.setDeviceMetricsOverride", {
    width,
    height,
    deviceScaleFactor: 1,
    mobile: false,
  });
  await page.waitForTimeout(300);
  const state = await page.evaluate(() => ({
    title: document.title,
    viewport: [window.innerWidth, window.innerHeight],
    document: [document.documentElement.scrollWidth, document.documentElement.scrollHeight],
    horizontalOverflow: document.documentElement.scrollWidth > document.documentElement.clientWidth,
    visibleText: document.body.innerText.slice(0, 1200),
    controls: [...document.querySelectorAll("input, button")].map((element) => ({
      tag: element.tagName,
      type: element.getAttribute("type"),
      name: element.getAttribute("name"),
      label: element.getAttribute("aria-label") || element.innerText,
      visible: !!(element.offsetWidth || element.offsetHeight),
    })),
  }));
  const path = `D:/ProjectsX/stu_system/docs/evidence/new-workspace/current-login-${width}x${height}.png`;
  await page.screenshot({ path, fullPage: true });
  results.push({ width, height, screenshot: path, ...state });
}

console.log(JSON.stringify({ taskSpaceId: task.spaceId, page: page.label, results }, null, 2));
