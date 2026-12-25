// Mide la carga de un front servido por nginx: primera visita, segunda visita y visita después de un despliegue.
//   node scripts/latencia/medir-carga.mjs <url> [--red 150:4000] [--repeticiones 5] [--selector css]
// La red se estrangula en el navegador (ida y vuelta en ms : kbit/s), para que el número no dependa de quién mide. Los
// pedidos se cuentan contra el servidor medido; lo de terceros (el motor de Flutter, en gstatic) va aparte.
// Con un certificado de prueba, SPKI=<huella base64> lo da por bueno. Ignorar todos los errores del certificado no sirve:
// Chromium deja de guardar lo que baja y la segunda visita se mide igual que la primera.
import { chromium } from 'playwright'

const [url, ...resto] = process.argv.slice(2)
const opcion = (n, d) => (resto.includes(n) ? resto[resto.indexOf(n) + 1] : d)
const [rtt, kbps] = opcion('--red', '150:4000').split(':').map(Number)
const repeticiones = Number(opcion('--repeticiones', '5'))
const selector = opcion('--selector', 'body')
const origen = new URL(url).origin
const mediana = (v) => [...v].sort((a, b) => a - b)[Math.floor(v.length / 2)]

async function visita(contexto) {
  const pagina = await contexto.newPage()
  const cdp = await contexto.newCDPSession(pagina)
  await cdp.send('Network.enable')
  await cdp.send('Network.emulateNetworkConditions', { offline: false, latency: rtt, downloadThroughput: (kbps * 1000) / 8, uploadThroughput: (kbps * 1000) / 8 })
  const [pedidos, soloPreguntar] = [new Map(), new Set()]
  cdp.on('Network.requestWillBeSent', (e) => pedidos.set(e.requestId, { id: e.requestId, url: e.request.url, bytes: 0, cache: false }))
  cdp.on('Network.requestServedFromCache', (e) => pedidos.get(e.requestId) && (pedidos.get(e.requestId).cache = true))
  cdp.on('Network.responseReceived', (e) => {
    const p = pedidos.get(e.requestId)
    if (p) Object.assign(p, { estado: e.response.status, cache: p.cache || e.response.fromDiskCache })
  })
  // El 304 solo se ve acá: `responseReceived` ya trae el 200 que el navegador armó con lo guardado.
  cdp.on('Network.responseReceivedExtraInfo', (e) => e.statusCode === 304 && soloPreguntar.add(e.requestId))
  cdp.on('Network.loadingFinished', (e) => pedidos.get(e.requestId) && (pedidos.get(e.requestId).bytes = e.encodedDataLength))
  const inicio = performance.now()
  await pagina.goto(url, { waitUntil: 'commit' })
  // Con «!» delante se espera a que desaparezca (la pantalla de carga de la app).
  await pagina.waitForSelector(selector.replace(/^!/, ''), { state: selector.startsWith('!') ? 'detached' : 'attached', timeout: 90_000 })
  const ms = performance.now() - inicio
  await pagina.waitForLoadState('networkidle', { timeout: 8000 }).catch(() => undefined)
  const todos = [...pedidos.values()].filter((p) => /^https?:/.test(p.url))
  const deRed = todos.filter((p) => !p.cache)
  const propios = deRed.filter((p) => p.url.startsWith(origen))
  await pagina.close()
  return { ms, propios: propios.length, revalidados: propios.filter((p) => soloPreguntar.has(p.id)).length, bytes: propios.reduce((a, p) => a + p.bytes, 0), terceros: deRed.length - propios.length }
}

const navegador = await chromium.launch({ args: process.env.SPKI ? [`--ignore-certificate-errors-spki-list=${process.env.SPKI}`] : [], ...(process.env.HTTPS_PROXY ? { proxy: { server: process.env.HTTPS_PROXY, bypass: '127.0.0.1' } } : {}) })
const [primeras, segundas] = [[], []]
for (let i = 0; i < repeticiones; i++) {
  const contexto = await navegador.newContext()
  primeras.push(await visita(contexto))
  segundas.push(await visita(contexto))
  await contexto.close()
}
await navegador.close()
const fila = (n, v) => `${n.padEnd(8)} ${String(Math.round(mediana(v.map((x) => x.ms)))).padStart(6)} ms (${Math.round(Math.min(...v.map((x) => x.ms)))}-${Math.round(Math.max(...v.map((x) => x.ms)))}) · ${v[0].propios} pedidos, ${v[0].revalidados} de solo preguntar · ${(v[0].bytes / 1024).toFixed(0)} KB · terceros ${v[0].terceros}`
console.log(`${url} · red ${rtt} ms, ${kbps} kbit/s · mediana de ${repeticiones} (mín-máx)`)
console.log(fila('primera', primeras))
console.log(fila('segunda', segundas))
