#!/usr/bin/env node
/**
 * Capturas de la página de prueba (regla 95.7): 3 viewports × 2 temas × estados, contra el DOBLE
 * declarado de L1/L2. Requiere `yarn demo` antes (lo hace `yarn capturas`). Sirve `dist/demo/browser`
 * con un servidor estático propio, abre Chromium con Playwright y falla si hay errores de consola,
 * excepciones de página o respuestas 4xx/5xx del servidor estático.
 *
 *   node pruebas/capturas.mjs [carpeta-de-salida]   (por omisión: ./capturas, ignorada por git)
 */
import { createServer } from 'node:http'
import { createRequire } from 'node:module'
import { mkdirSync, readFileSync, existsSync } from 'node:fs'
import { extname, join, resolve } from 'node:path'

const require = createRequire(import.meta.url)
const { chromium } = require('playwright')

const RAIZ = resolve(new URL('..', import.meta.url).pathname, 'dist/demo/browser')
const SALIDA = resolve(process.argv[2] ?? 'capturas')
const TIPOS = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.map': 'application/json' }

const VIEWPORTS = { movil: { width: 360, height: 780 }, tableta: { width: 820, height: 1000 }, escritorio: { width: 1440, height: 900 } }
const TEMAS = ['light', 'dark']
/** Estado → (query, acción en la página). */
const ESTADOS = {
  bandeja: ['escenario=correcto', null],
  conversacion: ['escenario=correcto', async (p) => abrir(p)],
  'conversacion-reacciones': ['escenario=correcto', async (p) => { await abrir(p); await p.getByRole('button', { name: /Acciones del mensaje de las/ }).first().click(); await p.getByRole('button', { name: /Reaccionar al mensaje de las/ }).first().click() }],
  'conversacion-opciones': ['escenario=correcto', async (p) => { await abrir(p); await p.getByText('Opciones del chat').click() }],
  'conversacion-error': ['escenario=correcto&falla=leerMensajes', async (p) => abrir(p)],
  'mover-a': ['escenario=correcto', async (p) => p.getByRole('button', { name: 'Mover la conversación con Ana R. a otra carpeta' }).click()],
  vacia: ['escenario=vacia', null],
  error: ['escenario=caida', null],
  'sin-permiso': ['escenario=ventas', null],
  tope: ['escenario=tope', null],
}

async function abrir(p) {
  await p.getByRole('button', { name: /Ana R\./ }).first().click()
  await p.getByRole('heading', { name: 'Ana R.' }).waitFor()
}

if (!existsSync(join(RAIZ, 'index.html'))) {
  console.error(`No está ${RAIZ}/index.html: corré «yarn demo» primero.`)
  process.exit(2)
}
mkdirSync(SALIDA, { recursive: true })

const servidor = createServer((req, res) => {
  const ruta = new URL(req.url, 'http://x').pathname
  const archivo = join(RAIZ, ruta === '/' || !extname(ruta) ? 'index.html' : ruta)
  if (!archivo.startsWith(RAIZ) || !existsSync(archivo)) {
    res.writeHead(404).end()
    return
  }
  res.writeHead(200, { 'content-type': TIPOS[extname(archivo)] ?? 'application/octet-stream' }).end(readFileSync(archivo))
})
await new Promise((ok) => servidor.listen(0, '127.0.0.1', ok))
const base = `http://127.0.0.1:${servidor.address().port}`

const problemas = []
const navegador = await chromium.launch()
let total = 0
try {
  for (const [vp, tam] of Object.entries(VIEWPORTS)) {
    for (const tema of TEMAS) {
      const contexto = await navegador.newContext({ viewport: tam, deviceScaleFactor: 1, colorScheme: tema, reducedMotion: 'reduce' })
      for (const [estado, [query, accion]] of Object.entries(ESTADOS)) {
        const pagina = await contexto.newPage()
        pagina.on('console', (m) => m.type() === 'error' && problemas.push(`${vp}/${tema}/${estado} consola: ${m.text()}`))
        pagina.on('pageerror', (e) => problemas.push(`${vp}/${tema}/${estado} excepción: ${e.message}`))
        pagina.on('response', (r) => r.status() >= 400 && problemas.push(`${vp}/${tema}/${estado} red: ${r.status()} ${r.url()}`))
        await pagina.goto(`${base}/?${query}&tema=${tema}`)
        await pagina.getByRole('heading', { name: 'Chats con clientes' }).waitFor()
        if (accion) await accion(pagina)
        await pagina.evaluate(() => document.fonts.ready)
        const nombre = `${vp}-${tema}-${estado}.png`
        await pagina.screenshot({ path: join(SALIDA, nombre), fullPage: false })
        console.log(`  ${nombre}`)
        total++
        await pagina.close()
      }
      await contexto.close()
    }
  }
} finally {
  await navegador.close()
  servidor.close()
}

console.log(`${total} capturas en ${SALIDA}`)
console.log(`consola: ${problemas.length} errores`)
for (const p of problemas) console.log(`  ${p}`)
process.exit(problemas.length ? 1 : 0)
