const task = await taskSpace(1);
const page = task.page("p1");
await page.reload();
await page.waitForLoadState();
const captcha = await page.fetch("/api/v1/auth/captcha", { timeout: 10000 });
let captchaState = { status: captcha.status };
try {
  const body = JSON.parse(captcha.body);
  captchaState = { status: captcha.status, success: body.success, hasChallenge: Boolean(body.data?.challengeId), hasImage: Boolean(body.data?.imageDataUri) };
} catch { captchaState.parseable = false; }
console.log({ taskSpaceId: task.spaceId, page: page.label, url: await page.url(), captcha: captchaState });
console.log(await page.snapshot());
