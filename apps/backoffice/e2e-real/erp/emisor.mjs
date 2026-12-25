// Emisor de ensayo: publica un JWKS y firma tokens con una clave que nace y muere con el proceso.
import http from 'node:http'; import { generateKeyPairSync, createSign } from 'node:crypto'
const { publicKey, privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 })
const jwk = { ...publicKey.export({ format: 'jwk' }), kid: 'ensayo', use: 'sig', alg: 'RS256' }
const b = (o) => Buffer.from(typeof o === 'string' ? o : JSON.stringify(o)).toString('base64url')
http.createServer((q, r) => {
  const u = new URL(q.url, 'http://x'); r.setHeader('content-type', 'application/json')
  if (u.pathname.endsWith('jwks.json')) return r.end(JSON.stringify({ keys: [jwk] }))
  const t = Math.floor(Date.now() / 1000)
  const h = `${b({ alg: 'RS256', kid: 'ensayo', typ: 'JWT' })}.${b({ iss: 'aportaya-identidad', aud: ['aportaya-erp'], sub: u.searchParams.get('sub'), rol: u.searchParams.get('rol'), permisos: u.searchParams.get('permisos').split(','), iat: t, exp: t + 7200 })}`
  r.end(JSON.stringify({ token: `${h}.${createSign('RSA-SHA256').update(h).sign(privateKey, 'base64url')}` }))
}).listen(9099, '127.0.0.1')
