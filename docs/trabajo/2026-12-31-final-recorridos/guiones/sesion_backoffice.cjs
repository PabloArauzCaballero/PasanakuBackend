/** Ingreso al backoffice REAL (contra la pila desechable) como un operador sintetico. Credenciales fuera del repo. */
const { createHmac } = require('node:crypto')
const fs = require('node:fs')
const { execFileSync } = require('node:child_process')
const OPS = JSON.parse(fs.readFileSync(`${process.env.CICLO_SECRETOS}/cargos.json`, 'utf8'))
const BASE = process.env.BACKOFFICE || 'http://127.0.0.1:4300'
/** El ultimo paso usado de cada operador queda en disco (fuera del repo): otra corrida no repite un codigo. */
const MARCA = `${process.env.CICLO_SECRETOS}/pasos-backoffice.json`
const usados = () => (fs.existsSync(MARCA) ? JSON.parse(fs.readFileSync(MARCA, 'utf8')) : {})

function totp(semilla, paso) {
  const alfa = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
  let bits = ''
  for (const c of semilla.replace(/=+$/, '')) bits += alfa.indexOf(c).toString(2).padStart(5, '0')
  const llave = Buffer.from(bits.match(/.{8}/g).map((x) => parseInt(x, 2)))
  const cont = Buffer.alloc(8)
  cont.writeBigUInt64BE(BigInt(paso))
  const h = createHmac('sha1', llave).update(cont).digest()
  const o = h[h.length - 1] & 15
  return String((h.readUInt32BE(o) & 0x7fffffff) % 1e6).padStart(6, '0')
}
/** Un codigo sirve una sola vez: espera el paso siguiente si ya se uso. */
async function codigo(alias) {
  for (;;) {
    const paso = Math.floor(Date.now() / 30000)
    if (paso > (usados()[alias] || 0)) {
      fs.writeFileSync(MARCA, JSON.stringify({ ...usados(), [alias]: paso }))
      return totp(OPS[alias].semilla, paso)
    }
    await new Promise((r) => setTimeout(r, 500))
  }
}
function vigilar(page) {
  const malas = []
  const consola = []
  page.on('response', (r) => {
    if (r.status() >= 400 && r.url().includes('/api/')) malas.push(`${r.status()} ${r.request().method()} ${new URL(r.url()).pathname}`)
  })
  page.on('console', (m) => {
    if (m.type() === 'error' && !m.text().startsWith('Failed to load resource')) consola.push(m.text().slice(0, 300))
  })
  return { malas, consola }
}
async function sesion(browser, alias, ancho = 1280) {
  const ctx = await browser.newContext({ baseURL: BASE, viewport: { width: ancho, height: 900 } })
  const page = await ctx.newPage()
  page.setDefaultTimeout(30000)
  const red = vigilar(page)
  await page.route('**/ingreso', async (route) => {
    const r = await route.fetch()
    const html = (await r.text()).replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>')
    await route.fulfill({ response: r, body: html })
  }, { times: 1 })
  await page.goto('/ingreso')
  await page.getByLabel('Correo o teléfono').fill(OPS[alias].telefono)
  await page.getByLabel('Contraseña', { exact: true }).fill(OPS[alias].clave)
  await page.getByRole('button', { name: 'Continuar' }).click()
  const autenticador = page.getByRole('textbox', { name: /Código (del autenticador|de verificación)/ })
  await autenticador.waitFor()
  const delCorreo = page.getByRole('textbox', { name: 'Código del correo' })
  if (await delCorreo.isVisible()) {
    // SUPER_ADMIN pide ademas un codigo por correo: sin buzon, se recupera del HMAC con la pimienta local.
    await delCorreo.fill(execFileSync('python3', [`${__dirname}/correo_superadmin.py`, 'codigo'], { encoding: 'utf8' }).trim())
  }
  await autenticador.fill(await codigo(alias))
  const entrar = page.getByRole('button', { name: 'Entrar' })
  if (await entrar.isEnabled().catch(() => false)) await entrar.click().catch(() => undefined)
  await page.waitForURL((u) => !u.pathname.startsWith('/ingreso') || u.pathname === '/ingreso/correo', { timeout: 40000 })
  await page.waitForLoadState('networkidle')
  // Sin correo cargado la pantalla deja seguir (CU-194): los operadores sinteticos no tienen buzon.
  if (page.url().includes('/ingreso/correo')) {
    await page.getByRole('button', { name: 'Seguir y confirmarlo la próxima vez' }).click()
    await page.waitForURL((u) => !u.pathname.startsWith('/ingreso'), { timeout: 40000 })
    await page.waitForLoadState('networkidle')
  }
  return { ctx, page, ...red }
}
/** Navega dentro de la aplicacion sin recargar (la sesion vive en memoria) y espera a que cambie la pantalla. */
async function ir(page, ruta) {
  const titulo = await page.title()
  const distinta = new URL(page.url()).pathname !== ruta.split('?')[0]
  await page.evaluate((r) => {
    history.pushState({}, '', r)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, ruta)
  if (distinta) await page.waitForFunction((t) => document.title !== t, titulo, { timeout: 30000 }).catch(() => undefined)
  await page.waitForLoadState('networkidle')
  await page.locator('ap-esqueleto').first().waitFor({ state: 'detached', timeout: 10000 }).catch(() => undefined)
}
module.exports = { OPS, sesion, ir, codigo }
