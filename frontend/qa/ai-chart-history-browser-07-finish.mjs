const task = await taskSpace(3)
await task.finish({ keep: [] })
console.log({ taskSpaceId: task.spaceId, finished: true })
