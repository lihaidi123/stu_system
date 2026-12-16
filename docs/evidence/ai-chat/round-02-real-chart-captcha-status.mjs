const task = await taskSpace(1);
const page = task.page("p1");
const captcha = await page.fetch("/api/v1/auth/captcha", { timeout: 10000 });
let captchaSummary = { status: captcha.status };
try {
  const body = JSON.parse(captcha.body);
  captchaSummary = { status: captcha.status, success: body.success, code: body.code, message: body.message };
} catch { captchaSummary.parseable = false; }
const health = await page.fetch("/actuator/health", { timeout: 10000 });
let healthSummary = { status: health.status };
try {
  const body = JSON.parse(health.body);
  healthSummary = { status: health.status, statusText: body.status };
} catch { healthSummary.parseable = false; }
console.log({ captcha: captchaSummary, health: healthSummary });
