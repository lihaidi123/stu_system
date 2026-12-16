import http from 'node:http'
import { createReadStream, statSync } from 'node:fs'
import { extname, resolve, sep } from 'node:path'

const root = resolve(process.cwd(), 'frontend/dist')
const apiPort = Number(process.env.AI_STREAM_RECOVERY_API_PORT || 8191)
const port = Number(process.env.AI_STREAM_RECOVERY_WEB_PORT || 5197)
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
  if (url.pathname.startsWith('/api/')) {
    const upstream = http.request({
      host: '127.0.0.1', port: apiPort, path: url.pathname + url.search,
      method: req.method, headers: req.headers,
    })
    upstream.on('response', response => {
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

  let path = resolve(root, `.${decodeURIComponent(url.pathname)}`)
  if (!path.startsWith(root + sep) && path !== root) {
    res.writeHead(403).end()
    return
  }
  try {
    if (!statSync(path).isFile()) path = resolve(root, 'index.html')
  } catch {
    path = resolve(root, 'index.html')
  }
  res.writeHead(200, { 'content-type': mime[extname(path)] || 'application/octet-stream' })
  createReadStream(path).pipe(res)
})

server.listen(port, '127.0.0.1')
process.on('SIGTERM', () => server.close(() => process.exit(0)))
