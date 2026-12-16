const task = await taskSpace(1);
await task.finish({ keep: ["p1"] });
console.log({ taskSpaceId: task.spaceId, kept: ["p1"] });
