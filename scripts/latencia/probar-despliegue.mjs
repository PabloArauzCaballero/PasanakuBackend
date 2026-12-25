// Prueba con Chromium que un despliegue no deja a nadie con la versión vieja. Sirve A, abre la página, cambia a B en la
// misma dirección y con la misma caché, y mira qué corre. Los index.html de A y B tienen que diferir en fecha o tamaño,
// como dos builds reales: el ETag de nginx sale de ahí.
//   node scripts/latencia/probar-despliegue.mjs <conf de nginx> <carpeta A> <carpeta B> <ruta perezosa>
import { execFileSync } from 'node:child_process'
import { readdirSync } from 'node:fs'
import { resolve } from 'node:path'
import { chromium } from 'playwright'

const [conf, a, b, ruta] = process.argv.slice(2)
const nombre = `probar-despliegue-${process.pid}`
const docker = (...args) => execFileSync('docker', args, { stdio: ['ignore', 'pipe', 'ignore'] }).toString()
const PUERTO = 18080
const base = `http://127.0.0.1:${PUERTO}`
async function desplegar(carpeta) {
  try { docker('rm', '-f', nombre) } catch { /* todavía no había */ }
  docker('run', '-d', '--name', nombre, '-p', `127.0.0.1:${PUERTO}:8080`, '-v', `${resolve(conf)}:/etc/nginx/conf.d/default.conf:ro`, '-v', `${resolve(carpeta)}:/usr/share/nginx/html:ro`, 'nginxinc/nginx-unprivileged:1.27-alpine')
  for (let i = 0; i < 100; i++) {
    if (await fetch(base).then((r) => r.ok, () => false)) return
    await new Promise((r) => setTimeout(r, 50))
  }
  throw new Error('nginx no levantó')
}
const codigoDe = (carpeta) => readdirSync(carpeta).find((n) => n.startsWith('main-'))
const corre = (pagina) => pagina.evaluate(() => [...document.scripts].map((s) => s.src).find((s) => s.includes('/main-')))
let fallas = 0
const verificar = (que, ok, detalle = '') => { console.log(`${ok ? 'ok   ' : 'FALLA'} ${que}${ok ? '' : ` ${detalle}`}`); if (!ok) fallas++ }

const navegador = await chromium.launch()
try {
  const pagina = await (await navegador.newContext()).newPage()
  // Sin reposo no hay precarga: así la sección todavía no está bajada cuando llega el despliegue, que es el caso difícil.
  await pagina.addInitScript(() => { window.requestIdleCallback = () => 0 })
  const lista = () => pagina.waitForSelector('app-root h1')
  verificar('A y B son versiones distintas', codigoDe(a) !== codigoDe(b))
  await desplegar(a)
  await pagina.goto(base); await lista()
  verificar('la primera visita corre A', (await corre(pagina)).includes(codigoDe(a)))
  await desplegar(b)
  let cargas = 0
  pagina.on('load', () => cargas++)
  await pagina.evaluate((r) => { history.pushState({}, '', r); dispatchEvent(new PopStateEvent('popstate')) }, ruta)
  await pagina.waitForFunction((c) => [...document.scripts].some((s) => s.src.includes(c)), codigoDe(b), { timeout: 15_000 }).catch(() => undefined)
  await lista()
  verificar('la pestaña abierta en A abre la sección pedida, con B', (await corre(pagina)).includes(codigoDe(b)) && pagina.url().endsWith(ruta), pagina.url())
  verificar('con una sola recarga', cargas === 1, cargas)
  await pagina.goto(base); await lista()
  verificar('la visita siguiente corre B, sin recarga forzada', (await corre(pagina)).includes(codigoDe(b)))
} finally {
  await navegador.close()
  try { docker('rm', '-f', nombre) } catch { /* ya no está */ }
}
console.log(fallas ? `${fallas} FALLAS` : 'TODO OK')
process.exit(fallas ? 1 : 0)
