const task = await taskSpace(3);
const page = task.page("p1");
const fs = await import("node:fs/promises");
const credentialFile = "C:/Users/ASUS/AppData/Local/Temp/stu-system-visual-credentials-20261128.json";
const users = JSON.parse(await fs.readFile(credentialFile, "utf8"));
await fs.rm(credentialFile, { force: true });

const viewportSizes = [[1440, 900], [1280, 800], [768, 1024]];
const coreViews = {
  ADMIN: [
    ["账户", "账户管理"],
    ["学生档案", "学生档案"],
    ["教学资料", "教学资料"],
    ["成绩管理", "成绩管理"],
  ],
  TEACHER: [["成绩录入", "成绩管理"], ["学生成绩", "学生档案"]],
  COUNSELOR: [["班级学生", "班级学生"], ["班级成绩", "班级成绩"]],
  STUDENT: [["我的成绩", "我的成绩"]],
};
const results = [];

async function setViewport(width, height) {
  await page.cdp("Emulation.setDeviceMetricsOverride", {
    width,
    height,
    deviceScaleFactor: 1,
    mobile: false,
  });
}

async function capture(role, view, width, height) {
  await page.waitForTimeout(350);
  const metrics = await page.evaluate(() => ({
    viewport: [innerWidth, innerHeight],
    document: [document.documentElement.scrollWidth, document.documentElement.scrollHeight],
    horizontalOverflow: document.documentElement.scrollWidth > document.documentElement.clientWidth,
    heading: document.querySelector("h1")?.innerText || "",
    alerts: [...document.querySelectorAll('[role="alert"], .error-banner')]
      .map((node) => node.innerText.trim()).filter(Boolean),
  }));
  const screenshot = `D:/ProjectsX/stu_system/docs/evidence/stage4/ego/unified-${role.toLowerCase()}-${view}-${width}x${height}.png`;
  await page.screenshot({ path: screenshot, fullPage: true });
  results.push({ role, view, width, height, screenshot, ...metrics });
}

for (const user of users) {
  await setViewport(1440, 900);
  await page.evaluate(() => {
    localStorage.removeItem("token");
    localStorage.removeItem("user");
  });
  await page.goto("http://127.0.0.1:5175/", { waitUntil: "domcontentloaded" });
  await page.fill('.login-form input[autocomplete="username"]', user.username);
  await page.fill('.login-form input[autocomplete="current-password"]', user.password);
  await page.click(".login-submit", { label: `sign in ${user.role.toLowerCase()}` });
  await page.waitForFunction(() => !!document.querySelector(".new-shell .new-nav"), undefined, { timeout: 15_000 });
  await page.waitForFunction(
    (expected) => JSON.parse(localStorage.getItem("user") || "{}").role === expected,
    user.role,
    { timeout: 10_000 },
  );

  const navLabels = await page.evaluate(() =>
    [...document.querySelectorAll(".new-nav button")].map((button) => button.innerText.trim()),
  );
  for (const [width, height] of viewportSizes) {
    await setViewport(width, height);
    await capture(user.role, "overview", width, height);
  }

  for (const [navLabel, heading] of coreViews[user.role]) {
    await setViewport(1440, 900);
    await page.click(`loc=role:button[name='${navLabel}']`, { label: `open ${user.role.toLowerCase()} ${navLabel}` });
    await page.waitForFunction((expected) => document.querySelector("h1")?.innerText === expected, heading, {
      timeout: 10_000,
    });
    await capture(user.role, navLabel.replaceAll("/", "-"), 1440, 900);
  }

  await setViewport(1440, 900);
  await page.click(".account-profile", { label: `open ${user.role.toLowerCase()} profile` });
  await page.waitForFunction(() => document.querySelector("h1")?.innerText === "个人中心", undefined, {
    timeout: 10_000,
  });
  await capture(user.role, "profile", 1440, 900);
  await setViewport(1440, 900);
  await page.focus(".new-brand");
  await page.keyboard.press("Tab");
  const keyboardFocus = await page.evaluate(() => ({
    element: document.activeElement?.innerText?.trim() || document.activeElement?.tagName,
    focusVisible: document.activeElement?.matches(":focus-visible") || false,
    outlineStyle: getComputedStyle(document.activeElement).outlineStyle,
  }));

  results.push({ role: user.role, navigation: navLabels, keyboardFocus });
}

const summaryPath = "D:/ProjectsX/stu_system/docs/evidence/stage4/ego/unified-role-review-results.json";
await fs.writeFile(summaryPath, JSON.stringify(results, null, 2), "utf8");
console.log(JSON.stringify({
  taskSpaceId: task.spaceId,
  page: page.label,
  summaryPath,
  screens: results.filter((item) => item.screenshot).length,
  horizontalOverflow: results.filter((item) => item.screenshot && item.horizontalOverflow)
    .map(({ role, view, width, document }) => ({ role, view, width, documentWidth: document[0] })),
  keyboardFocus: results.filter((item) => item.keyboardFocus)
    .map(({ role, keyboardFocus }) => ({ role, keyboardFocus })),
}));
