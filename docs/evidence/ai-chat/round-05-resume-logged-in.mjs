const space = await (async () => {
  const entry = (await listTaskSpaces()).find((s) => s.id === 1);
  if (!entry) throw new Error("Existing real chart validation task space 1 is unavailable");
  return entry.ownership === "user" ? await claimTaskSpace(1) : await takeOverTaskSpace(1);
})();
const page = (await space.pages())[0] ?? await space.adopt((await space.tabs())[0].page);
console.log({ taskSpaceId: space.spaceId, page: page.label, url: await page.url() });
console.log(await page.snapshot());
