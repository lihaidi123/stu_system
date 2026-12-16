import http from 'node:http'
import { createReadStream, statSync } from 'node:fs'
import { extname, resolve, sep } from 'node:path'

const root = resolve(process.cwd(), 'frontend/dist')
const apiPort = Number(process.env.AI_WRITE_RST_API_PORT || 8205)
const port = Number(process.env.AI_WRITE_RST_WEB_PORT || 8192)
let executeRequests = 0
let committedResponsesReset = 0
let resetFirstExecute = true
let heldReplay = null
let executeRequestIds = []
let executeStatuses = []
const mime = {
  '.css': 'text/css; charset=utf-8',
  '.html': 'text/html; charset=utf-8',
  '.ico': 'image/x-icon',
  '.js': 'text/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url || '/', `http://127.0.0.1:${port}`)
  if (url.pathname === '/__qa/reset' && req.method === 'POST') {
    executeRequests = 0
    committedResponsesReset = 0
    resetFirstExecute = true
    heldReplay = null
    executeRequestIds = []
    executeStatuses = []
    res.writeHead(200, { 'content-type': 'application/json', 'cache-control': 'no-store' })
    res.end(JSON.stringify({ reset: true }))
    return
  }
  if (url.pathname === '/__qa/release-replay' && req.method === 'POST') {
    const replay = heldReplay
    heldReplay = null
    if (!replay) {
      res.writeHead(409, { 'content-type': 'application/json', 'cache-control': 'no-store' })
      res.end(JSON.stringify({ released: false }))
      return
    }
    replay.response.writeHead(replay.statusCode, {
      'content-type': replay.contentType,
      'content-length': replay.body.length,
      'cache-control': 'no-store',
    })
    replay.response.end(replay.body)
    res.writeHead(200, { 'content-type': 'application/json', 'cache-control': 'no-store' })
    res.end(JSON.stringify({ released: true, statusCode: replay.statusCode }))
    return
  }
  if (url.pathname === '/__qa/state') {
    const body = JSON.stringify({ executeRequests, committedResponsesReset, replayAwaitingRelease: Boolean(heldReplay),
      executeRequestIdsMatch: executeRequestIds.length > 1 && executeRequestIds.every(id => id === executeRequestIds[0]), executeStatuses })
    res.writeHead(200, { 'content-type': 'application/json', 'content-length': Buffer.byteLength(body), 'cache-control': 'no-store' })
    res.end(body)
    return
  }
  if (url.pathname.startsWith('/api/')) {
    const isExecute = req.method === 'POST' && /^\/api\/v1\/ai\/assistant\/write-drafts\/[0-9a-f-]+\/execute$/i.test(url.pathname)
    if (isExecute) {
      executeRequests++
      const requestChunks = []
      req.on('data', chunk => requestChunks.push(Buffer.from(chunk)))
      req.on('end', () => {
        try { executeRequestIds.push(JSON.parse(Buffer.concat(requestChunks).toString('utf8')).requestId || 'missing') }
        catch { executeRequestIds.push('invalid') }
      })
    }
    const upstream = http.request({
      host: '127.0.0.1', port: apiPort, path: url.pathname + url.search,
      method: req.method, headers: { ...req.headers, host: `127.0.0.1:${apiPort}` },
    })
    upstream.on('response', response => {
      if (isExecute) executeStatuses.push(response.statusCode || 0)
      if (isExecute && resetFirstExecute) {
        resetFirstExecute = false
        response.resume()
        response.on('end', () => {
          committedResponsesReset++
          res.socket?.resetAndDestroy()
        })
        response.on('aborted', () => res.socket?.resetAndDestroy())
        response.on('error', () => res.socket?.resetAndDestroy())
        return
      }
      if (isExecute && !heldReplay) {
        const chunks = []
        response.on('data', chunk => chunks.push(chunk))
        response.on('end', () => {
          heldReplay = {
            response: res,
            statusCode: response.statusCode || 502,
            contentType: response.headers['content-type'] || 'application/json',
            body: Buffer.concat(chunks),
          }
        })
        response.on('aborted', () => res.destroy())
        response.on('error', () => res.destroy())
        return
      }
      res.writeHead(response.statusCode || 502, response.headers)
      response.on('aborted', () => res.destroy())
      response.on('error', () => res.destroy())
      response.pipe(res)
    })
    upstream.on('error', () => res.destroy())
    req.on('aborted', () => upstream.destroy())
    req.pipe(upstream)
    return
  }

  let filePath = resolve(root, `.${decodeURIComponent(url.pathname)}`)
  if (!filePath.startsWith(root + sep) && filePath !== root) {
    res.writeHead(403).end()
    return
  }
  try {
    if (!statSync(filePath).isFile()) filePath = resolve(root, 'index.html')
  } catch {
    filePath = resolve(root, 'index.html')
  }
  res.writeHead(200, { 'content-type': mime[extname(filePath)] || 'application/octet-stream' })
  createReadStream(filePath).pipe(res)
})

server.listen(port, '127.0.0.1')
process.on('SIGTERM', () => server.close(() => process.exit(0)))
