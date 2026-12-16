import { createHmac, randomUUID } from 'node:crypto'

const secret = 'stage-4-integration-secret-at-least-32-bytes'
const now = Math.floor(Date.now() / 1000)
const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url')
const payload = Buffer.from(JSON.stringify({
  sub: '1', username: 'admin', role: 'ADMIN', version: 0, studentId: null,
  jti: randomUUID(), iat: now, exp: now + 3600,
})).toString('base64url')
const signingInput = `${header}.${payload}`
const signature = createHmac('sha256', secret).update(signingInput).digest('base64url')
export const syntheticAdminBearer = `${signingInput}.${signature}`
