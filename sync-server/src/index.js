// TachiRedo sync server: just enough WebDAV for the phone and PC apps, on Cloudflare's free plan.
// One file, kept in a Durable Object. The first username and password that save something own the server.
const CHUNK = 1024 * 1024
const MAX = 100 * 1024 * 1024
const tag = (t) => (t || '').replace(/^W\//, '').replace(/"/g, '')
const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('')
const digest = async (bytes) => hex(await crypto.subtle.digest('SHA-256', bytes))

export class Store {
  constructor(state) {
    this.state = state
    this.storage = state.storage
  }

  // One request at a time: the If-Match check and the write after it must not be split by another device's write
  fetch(request) {
    const run = () => this.handle(request)
    const next = (this.queue || Promise.resolve()).then(run, run)
    this.queue = next.catch(() => {})
    return next
  }

  async handle(request) {
    const given = request.headers.get('Authorization') || ''
    if (!given.startsWith('Basic ')) {
      return new Response('Sign in', { status: 401, headers: { 'WWW-Authenticate': 'Basic realm="TachiRedo"' } })
    }
    // An app whose login is not typed in yet must not become the owner
    let login = ''
    try { login = atob(given.slice(6)) } catch {}
    const colon = login.indexOf(':')
    if (!login.slice(0, Math.max(colon, 0)).trim() || !login.slice(colon + 1)) return new Response('Enter a username and password', { status: 401 })
    const who = await digest(new TextEncoder().encode(given))
    let owner = await this.storage.get('owner')
    // A server claimed with an empty login by an older version counts as new
    const abandoned = owner === (await digest(new TextEncoder().encode('Basic Og==')))
    if (abandoned) owner = undefined
    if (owner && owner !== who) return new Response('Wrong username or password', { status: 401 })

    if (request.method === 'MKCOL') return new Response(null, { status: 201 })
    if (!new URL(request.url).pathname.endsWith('/backup.proto')) return new Response('Not found', { status: 404 })

    const stored = await this.storage.get('meta')
    const meta = abandoned ? undefined : stored
    if (request.method === 'GET' || request.method === 'HEAD') {
      if (!meta) return new Response(null, { status: 404 })
      const headers = { ETag: `"${meta.etag}"`, 'Cache-Control': 'no-store, no-transform', 'Content-Type': 'application/octet-stream' }
      if (tag(request.headers.get('If-None-Match')) === meta.etag) return new Response(null, { status: 304, headers })
      if (request.method === 'HEAD') return new Response(null, { headers })
      const out = new Uint8Array(meta.size)
      for (let i = 0; i * CHUNK < meta.size; i++) out.set(new Uint8Array(await this.storage.get(`part:${i}`)), i * CHUNK)
      return new Response(out, { headers })
    }
    if (request.method === 'PUT') {
      const match = request.headers.get('If-Match')
      if (match && (!meta || tag(match) !== meta.etag)) return new Response('Changed by another device', { status: 412 })
      const body = new Uint8Array(await request.arrayBuffer())
      if (!body.length) return new Response('Empty', { status: 400 })
      if (body.length > MAX) return new Response('Too large', { status: 413 })
      const etag = await digest(body)
      await this.state.storage.transaction(async (tx) => {
        if (!owner) await tx.put('owner', who)
        for (let i = 0; abandoned && stored && i * CHUNK < stored.size; i++) await tx.delete(`part:${i}`)
        const parts = Math.ceil(body.length / CHUNK)
        for (let i = 0; i < parts; i++) await tx.put(`part:${i}`, body.slice(i * CHUNK, (i + 1) * CHUNK))
        for (let i = parts; meta && i * CHUNK < meta.size; i++) await tx.delete(`part:${i}`)
        await tx.put('meta', { etag, size: body.length })
      })
      return new Response(null, { status: 201, headers: { ETag: `"${etag}"` } })
    }
    return new Response(null, { status: 405 })
  }
}

export default {
  fetch(request, env) {
    const url = new URL(request.url)
    if (url.pathname === '/' && request.method === 'GET') {
      return new Response(`Your TachiRedo sync server is running.\n\nIn TachiRedo choose Sync > WebDAV and enter:\n  Server address: ${url.origin}\n  Username and password: any you like. Use the same ones on every device.\n`)
    }
    return env.STORE.get(env.STORE.idFromName('library')).fetch(request)
  },
}
