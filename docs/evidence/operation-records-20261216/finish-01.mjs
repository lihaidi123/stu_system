const task = await taskSpace(18)
await task.finish({ keep: [] })
console.log('browser task space finished')
