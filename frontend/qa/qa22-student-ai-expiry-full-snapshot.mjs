const task = await taskSpace(33)
console.log(await task.page("p1").snapshot())
