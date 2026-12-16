import assert from 'node:assert/strict'
import test from 'node:test'
import { recoverStreamReadFailure } from '../src/assistant-stream-recovery.js'

test('reader rejection clears incomplete text and chart state while preserving a recovery error', () => {
  const assistant = { text: 'partial untrusted answer', chartPending: true, status: 'RUNNING' }
  const error = recoverStreamReadFailure(assistant, new TypeError('connection reset'), { aborted: false })

  assert.equal(assistant.text, '')
  assert.equal(assistant.chartPending, false)
  assert.equal(assistant.status, 'FAILED')
  assert.equal(error.code, 'AI_STREAM_INTERRUPTED')
  assert.match(error.message, /检查会话状态/)
})

test('intentional aborts remain aborts and do not become recoverable stream failures', () => {
  const assistant = { text: 'draft', chartPending: true, status: 'RUNNING' }
  const abort = Object.assign(new Error('aborted'), { name: 'AbortError' })

  assert.throws(() => recoverStreamReadFailure(assistant, abort, { aborted: false }), error => error === abort)
  assert.equal(assistant.text, 'draft')
  assert.equal(assistant.chartPending, true)
  assert.equal(assistant.status, 'RUNNING')
})
