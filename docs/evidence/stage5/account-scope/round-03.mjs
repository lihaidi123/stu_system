const task = await taskSpace('stage5 account scope dialog review')
const receipt = await task.finish({ keep: [] })
console.log(JSON.stringify(receipt))
