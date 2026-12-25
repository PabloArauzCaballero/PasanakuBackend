// T2 · canal en vivo de soporte por Kong con servicios reales. uso: node ws_soporte.mjs <archivo con {ana,otra,soporte}: tokens>
import fs from 'node:fs'
const t = JSON.parse(fs.readFileSync(process.argv[2])), B = 'http://127.0.0.1/api/v1/conversaciones', esperar = (ms) => new Promise((r) => setTimeout(r, ms))
const api = async (m, r, tk, c) => { const x = await fetch(B + r, { method: m, headers: { Authorization: 'Bearer ' + tk, 'Content-Type': 'application/json' }, body: c && JSON.stringify(c) }); return { s: x.status, b: await x.json().catch(() => null) } }
const abrir = async (tk, ruta, boletoFijo) => { const b = boletoFijo ?? (await api('POST', ruta, tk)).b.boleto; const w = new WebSocket('ws://127.0.0.1/api/v1/conversaciones/tiempo-real', 'aportaya.chat.v1'); const o = { boleto: b, marcos: [], cierre: null }
  w.onmessage = (m) => { const d = JSON.parse(m.data); d.tipo === 'ping' ? w.send(JSON.stringify({ tipo: 'pong', n: d.n })) : o.marcos.push({ ...d, en: Date.now() }) }; w.onclose = (e) => (o.cierre = e.code); w.onopen = () => w.send(JSON.stringify({ tipo: 'autenticar', boleto: b })); await esperar(1500); o.w = w; return o }
const id = () => crypto.randomUUID(), At = '/soporte/atencion/tiempo-real/boletos', Pe = '/soporte/tiempo-real/boletos', res = []
const T = (await api('POST', '/soporte/tickets', t.ana, { idCliente: id(), categoria: 'PAGOS', asunto: 'Prueba en vivo', descripcion: 'Texto sintetico' })).b.ticketId
await api('PUT', '/soporte/atencion/operadores/yo', t.soporte, { alias: 'Sofi' }); await api('POST', `/soporte/atencion/tickets/${T}/toma`, t.soporte)
const op = await abrir(t.soporte, At), ana = await abrir(t.ana, Pe), otra = await abrir(t.otra, Pe)
res.push(['autentican los tres', [op, ana, otra].every((o) => o.marcos[0]?.tipo === 'listo')])
const del = (o, d) => o.marcos.filter((m) => m.en >= d && JSON.stringify(m).includes(T))
let d = Date.now(); await api('POST', `/soporte/tickets/${T}/mensajes`, t.ana, { idCliente: id(), texto: 'contenido-reservado' }); await esperar(2500)
let a = del(op, d); res.push(['la persona escribe y el operador se entera', a.length > 0, a[0] && a[0].en - d + ' ms'])
res.push(['el aviso no lleva el texto', !JSON.stringify(op.marcos).includes('contenido-reservado')])
d = Date.now(); await api('POST', `/soporte/atencion/tickets/${T}/mensajes`, t.soporte, { idCliente: id(), texto: 'respuesta' }); await esperar(2500)
a = del(ana, d); res.push(['el operador responde y la persona se entera', a.length > 0, a[0] && a[0].en - d + ' ms'])
d = Date.now(); await api('POST', `/soporte/atencion/tickets/${T}/notas`, t.soporte, { idCliente: id(), texto: 'interna' }); await esperar(2000); res.push(['una nota interna no avisa a la persona', del(ana, d).length === 0])
res.push(['otra persona no recibe nada del ticket', del(otra, 0).length === 0])
const malo = await abrir(null, null, 'boleto-inventado'), rep = await abrir(null, null, ana.boleto); await esperar(500)
res.push(['boleto inventado se cierra', malo.cierre !== null, malo.cierre], ['boleto ya usado se cierra', rep.cierre !== null, rep.cierre])
for (const r of res) console.log(r[1] ? 'ANDA ' : 'FALLA', r[0], r[2] ?? ''); process.exit(res.every((r) => r[1]) ? 0 : 1)
