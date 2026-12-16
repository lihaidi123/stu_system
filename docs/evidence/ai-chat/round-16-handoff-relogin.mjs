const task = await taskSpace(1);
await task.handOff();
console.log({ taskSpaceId: task.spaceId, page: task.userPage()?.label ?? "p1" });
