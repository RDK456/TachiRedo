// node test.mjs: the server against an in-memory stand-in for Durable Object storage
import assert from 'node:assert/strict'
import worker, { Store } from './src/index.js'

const map = new Map()
const storage = {
  get: async (k) => map.get(k),
  put: async (k, v) => void map.set(k, v),
  delete: async (k) => void map.delete(k),
  transaction: async (fn) => fn(storage),
}
const store = new Store({ storage })
const env = { STORE: { idFromName: (n) => n, get: () => store } }
const call = (method, headers = {}, body, user = 'me:pw') =>
  worker.fetch(new Request('https://x.test/komikku/backup.proto', { method, body, headers: { Authorization: 'Basic ' + btoa(user), ...headers } }), env)

assert.equal((await worker.fetch(new Request('https://x.test/komikku/backup.proto'), env)).status, 401)
assert.equal((await call('GET')).status, 404)
const big = new Uint8Array(2_500_000).map((_, i) => i % 251)
let r = await call('PUT', {}, big)
assert.equal(r.status, 201)
const first = r.headers.get('ETag')
r = await call('GET')
assert.deepEqual(new Uint8Array(await r.arrayBuffer()), big)
assert.equal((await call('GET', {}, undefined, 'other:guess')).status, 401)
assert.equal((await call('GET', { 'If-None-Match': first })).status, 304)
// the phone sends the tag without quotes
assert.equal((await call('PUT', { 'If-Match': first.replaceAll('"', '') }, new Uint8Array([1, 2, 3]))).status, 201)
assert.equal((await call('PUT', { 'If-Match': first }, new Uint8Array([9]))).status, 412)
assert.deepEqual(new Uint8Array(await (await call('GET')).arrayBuffer()), new Uint8Array([1, 2, 3]))
assert.equal(map.has('part:1'), false, 'old parts are removed')
// no login typed in yet: refused, and nobody becomes the owner by it
map.clear()
for (const login of [':', 'me:', ':pw']) assert.equal((await call('PUT', {}, new Uint8Array([1]), login)).status, 401)
assert.equal(map.has('owner'), false)
// a server an older version let an empty login claim is free again, and its file is not shown
assert.equal((await call('PUT', {}, new Uint8Array([7]))).status, 201)
map.set('owner', [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode('Basic Og==')))].map((b) => b.toString(16).padStart(2, '0')).join(''))
assert.equal((await call('GET', {}, undefined, 'new:one')).status, 404)
assert.equal((await call('PUT', {}, new Uint8Array([8]), 'new:one')).status, 201)
assert.equal((await call('GET')).status, 401)
console.log('ok')
