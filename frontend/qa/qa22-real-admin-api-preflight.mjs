import { syntheticAdminBearer } from './qa22-real-admin-bearer.mjs'

const response = await fetch('http://127.0.0.1:8192/api/v1/me/profile', {
  headers: { Authorization: `Bearer ${syntheticAdminBearer}` },
})
const payload = await response.json()
if (!response.ok || payload.data?.role !== 'ADMIN' || payload.data?.username !== 'admin') {
  throw new Error(`Real isolated ADMIN preflight failed: status=${response.status}, payload=${JSON.stringify(payload)}`)
}
console.log(JSON.stringify({ status: response.status, role: payload.data.role, username: payload.data.username, id: payload.data.id }))
