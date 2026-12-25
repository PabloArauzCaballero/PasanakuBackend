// Capturas del backoffice real (ng serve :4300 -> proxy_local :8080 -> servicios locales). Sintetico; sin PII en pantalla de la cola.
//   CLAVE_DEV=... node capturas_backoffice.js   (usa /tmp/ensayo-ejec4/operadores.json para el TOTP)
const { chromium } = require('playwright')
const crypto = require('crypto')
const fs = require('fs')
const semillas = JSON.parse(fs.readFileSync('/tmp/ensayo-ejec4/operadores.json')).semillas
const clave = process.env.CLAVE_DEV
const alfabeto = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
const b32 = (t) => { let b = ''; for (const c of t.replace(/=+$/, '')) b += alfabeto.indexOf(c).toString(2).padStart(5, '0'); const o = []; for (let i = 0; i + 8 <= b.length; i += 8) o.push(parseInt(b.slice(i, i + 8), 2)); return Buffer.from(o) }
const totp = (s, paso) => { const c = Buffer.alloc(8); c.writeBigUInt64BE(BigInt(paso)); const h = crypto.createHmac('sha1', b32(s)).update(c).digest(); const o = h[h.length - 1] & 15; return String((h.readUInt32BE(o) & 0x7fffffff) % 1000000).padStart(6, '0') }
const ultimo = {}
async function codigo(cuenta) { for (;;) { const p = Math.floor(Date.now() / 30000); if (p > (ultimo[cuenta] || 0)) { ultimo[cuenta] = p; return totp(semillas[cuenta], p) } await new Promise((r) => setTimeout(r, 1000)) } }
async function ingresar(page, cuenta, tel) {
  await page.route('**/ingreso', async (route) => { const r = await route.fetch(); const html = await r.text(); await route.fulfill({ response: r, body: html.replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>') }) }, { times: 1 })
  await page.goto('http://127.0.0.1:4300/ingreso')
  await page.getByLabel('Correo o teléfono').fill(tel)
  await page.getByLabel('Contraseña', { exact: true }).fill(clave)
  await page.getByRole('button', { name: 'Continuar' }).click()
  await page.getByLabel('Código de verificación').fill(await codigo(cuenta))
  await page.waitForURL(/\/tablero$/, { timeout: 40000 })
}
async function ir(page, ruta) { await page.evaluate((r) => { history.pushState({}, '', r); window.dispatchEvent(new PopStateEvent('popstate')) }, ruta); await page.waitForLoadState('networkidle') }
;(async () => {
  const salida = []
  const navegador = await chromium.launch()
  for (const [nombre, vp] of [['escritorio', { width: 1280, height: 900 }], ['movil', { width: 360, height: 780 }]]) {
    for (const tema of ['light', 'dark']) {
      const ctx = await navegador.newContext({ viewport: vp, colorScheme: tema })
      const page = await ctx.newPage()
      const errores = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text().slice(0, 160)) })
      page.on('response', (r) => { if (r.status() >= 500) errores.push(`${r.status()} ${new URL(r.url()).pathname}`) })
      await ingresar(page, 'USR000007', '+59171000007')
      await ir(page, '/cumplimiento/verificaciones')
      await page.waitForTimeout(1500)
      await page.screenshot({ path: `h7s2m1-cola-${nombre}-${tema}.png`, fullPage: true })
      const texto = await page.locator('body').innerText()
      salida.push(`${nombre}/${tema}: EN_REVISION=${/EN_REVISION|En revisión|En revision/i.test(texto)} sinEspacio_EnRevision=${/EnRevision/.test(texto)} errores=${JSON.stringify(errores)}`)
      if (nombre === 'escritorio' && tema === 'light') fs.writeFileSync('h7s2m1-cola-texto.txt', texto.slice(0, 3000))
      await ctx.close()
    }
  }
  await navegador.close()
  fs.writeFileSync('h7s2m1-capturas-resumen.txt', salida.join('\n') + '\n')
  console.log(salida.join('\n'))
})()
