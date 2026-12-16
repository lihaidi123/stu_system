export function recoverStreamReadFailure(assistant, error, signal) {
  if (signal?.aborted || error?.name === 'AbortError') throw error
  assistant.text = ''
  assistant.chartPending = false
  assistant.status = 'FAILED'
  return Object.assign(new Error('连接中断，回答未完整。请先检查会话状态，再决定是否重新提问。'), {
    code: 'AI_STREAM_INTERRUPTED',
  })
}
