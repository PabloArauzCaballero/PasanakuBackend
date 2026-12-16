// L9 · E2E of «Nueva versión» against the REAL tarifas service and REAL PostgreSQL, through the real backoffice
// (`ng serve` + proxy.l9-tarifas.json). Only identidad is a DECLARED DOUBLE (rule 65): the session refresh is answered
// with a token signed by the local JWKS double that tarifas trusts (JWKS_URI). Run:
//   TOKENS=<tokens.json> SALIDA=<dir> node nueva-version.l9.mjs
import { execFileSync } from 'node:child_process'
import { mkdirSync, readFileSync } from 'node:fs'
import { chromium } from 'playwright'

const BASE = 'http://127.0.0.1:4300'
const tokens = JSON.parse(readFileSync(process.env.TOKENS, 'utf8'))
const salida = process.env.SALIDA
mkdirSync(salida, { recursive: true })
const VIEWPORTS = { movil: { width: 390, height: 844 }, tablet: { width: 834, height: 1112 }, escritorio: { width: 1280, height: 900 } }
const sql = (q) => execFileSync('psql', ['-h', '127.0.0.1', '-p', '5433', '-U', 'pasanaku', '-d', 'pasanaku', '-Atc', q], { env: { ...process.env, PGPASSWORD: 'pasanaku' } }).toString().trim()
const log = (...a) => console.log(...a)
const fallas = []
const esperar = (cond, msg) => { if (!cond) { fallas.push(msg); log('FAIL', msg) } else log('PASS', msg) }

async function abrir(browser, { viewport, tema, token = tokens.acceso, permisos = ['TARIFARIO_PUBLICAR'] }) {
  const ctx = await browser.newContext({ viewport, colorScheme: tema, deviceScaleFactor: 1 })
  const page = await ctx.newPage()
  const problemas = []
  page.on('console', (m) => { if (m.type() === 'error') problemas.push(`console: ${m.text()}`) })
  page.on('response', (r) => { if (r.status() >= 400 && !r.url().includes('/sesion/refrescar')) problemas.push(`${r.status()} ${r.request().method()} ${r.url()}`) })
  await page.route('**/*', async (route) => {
    const req = route.request()
    if (req.url().endsWith('/sesion/refrescar')) return route.fulfill({ status: 200, json: { acceso: token, permisos, rol: 'ADMIN_PLATAFORMA' } })
    if (req.resourceType() === 'document') {
      const r = await route.fetch()
      const html = (await r.text()).replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>')
      return route.fulfill({ response: r, body: html })
    }
    return route.fallback()
  })
  await page.goto(`${BASE}/configuracion/tarifario`)
  await page.getByText('Tarifario general v1').first().waitFor({ timeout: 60_000 })
  return { ctx, page, problemas }
}

async function completar(page) {
  await page.getByRole('button', { name: 'Nueva versión' }).click()
  await page.getByLabel('Nombre de la versión').fill('Tarifario general 2027')
  await page.getByLabel('Tipo de cambio').selectOption('INCREMENTO')
  await page.getByLabel('Días de preaviso').fill('30')
  await page.getByLabel('Acta del comité que la aprobó').fill('ACTA-SINT-2026-12')
  await page.getByLabel('Enlace al documento publicado').fill('https://aportaya.test/tarifario/general-v2.pdf')
  await page.getByLabel('Huella SHA-256 del documento').fill('d'.repeat(64))
  await page.getByLabel('Canal por el que se avisa').fill('CORREO')
  await page.getByLabel(/Delta de ingreso estimado/).fill('1200.00')
}

// Same launch flag as apps/backoffice/playwright*.config.ts: Chromium blocks Vite's HMR socket otherwise (environment, not product).
const browser = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
try {
  // 1 · Visual proof of the form (not submitted), 3 viewports x 2 themes.
  for (const [nombre, viewport] of Object.entries(VIEWPORTS)) {
    for (const tema of ['light', 'dark']) {
      const { ctx, page, problemas } = await abrir(browser, { viewport, tema })
      await page.screenshot({ path: `${salida}/historial-${nombre}-${tema}.png`, fullPage: true })
      await completar(page)
      await page.getByRole('heading', { name: /Nueva versión de GENERAL/ }).scrollIntoViewIfNeeded()
      await page.screenshot({ path: `${salida}/formulario-${nombre}-${tema}.png`, fullPage: true })
      await page.getByRole('button', { name: 'Publicar versión' }).click({ trial: true })
      esperar(problemas.length === 0, `consola y red limpias (${nombre}/${tema}): ${problemas.join(' | ') || 'sin errores'}`)
      await ctx.close()
    }
  }
  // Client validation: empty submit sends nothing.
  {
    const { ctx, page } = await abrir(browser, { viewport: VIEWPORTS.escritorio, tema: 'light' })
    await page.getByRole('button', { name: 'Nueva versión' }).click()
    let posts = 0
    page.on('request', (r) => { if (r.method() === 'POST' && r.url().includes('/tarifas/tarifarios')) posts++ })
    await page.getByRole('button', { name: 'Publicar versión' }).click()
    await page.getByText('Completá este campo.').first().waitFor()
    esperar(posts === 0, 'formulario vacío: no sale ningún POST y marca los campos')
    await page.screenshot({ path: `${salida}/validacion-escritorio-light.png`, fullPage: true })
    await ctx.close()
  }
  // 2 · UI -> request -> response -> persistence -> reload -> UI.
  const antes = sql("select count(*) from catalogo.tarifario where codigo='GENERAL'")
  const { ctx, page, problemas } = await abrir(browser, { viewport: VIEWPORTS.escritorio, tema: 'light' })
  await completar(page)
  const [req, res] = await Promise.all([
    page.waitForRequest((r) => r.method() === 'POST' && r.url().endsWith('/tarifas/tarifarios')),
    page.waitForResponse((r) => r.request().method() === 'POST' && r.url().endsWith('/tarifas/tarifarios')),
    page.getByRole('button', { name: 'Publicar versión' }).click(),
  ])
  const cuerpo = await res.json()
  log('REQUEST', JSON.stringify({ ...req.postDataJSON(), idempotencyKey: req.headers()['idempotency-key'] ? '<uuid presente>' : 'FALTA' }))
  log('RESPONSE', res.status(), JSON.stringify(cuerpo))
  esperar(res.status() === 201 && cuerpo.version === 2 && cuerpo.estado === 'EN_PREAVISO', 'respuesta 201 con v2 EN_PREAVISO')
  await page.getByText('GENERAL v2 quedó publicada en preaviso').waitFor()
  const fila = sql(`select codigo||'|'||version||'|'||estado||'|'||dias_preaviso||'|'||(vigente_desde > now() + interval '29 days')||'|'||acta_aprobacion||'|'||(tarifario_anterior_id is not null) from catalogo.tarifario where id='${cuerpo.tarifarioNuevoId}'`)
  log('DB', fila)
  esperar(fila === 'GENERAL|2|EN_PREAVISO|30|true|ACTA-SINT-2026-12|true', 'persistida: v2 EN_PREAVISO, 30 días, vigencia futura, acta y anterior')
  esperar(Number(sql("select count(*) from catalogo.tarifario where codigo='GENERAL'")) === Number(antes) + 1, 'exactamente una fila nueva')
  await page.screenshot({ path: `${salida}/publicada-escritorio-light.png`, fullPage: true })
  await page.reload()
  await page.getByRole('cell', { name: 'GENERAL' }).first().waitFor()
  const filas = await page.locator('tbody tr').allInnerTexts()
  log('UI tras recargar', JSON.stringify(filas.map((f) => f.replace(/\s+/g, ' ').slice(0, 90))))
  esperar(filas.some((f) => /GENERAL\s+2\s+Tarifario general 2027/.test(f) && f.includes('En preaviso')), 'tras recargar la v2 sigue visible en preaviso')
  esperar(problemas.length === 0, `consola y red limpias en la publicación: ${problemas.join(' | ') || 'sin errores'}`)
  await ctx.close()
  // 3 · Real AP-CU34-07: publish again from v1, which now has a successor.
  {
    const { ctx, page, problemas } = await abrir(browser, { viewport: VIEWPORTS.escritorio, tema: 'dark' })
    await completar(page)
    const [res] = await Promise.all([
      page.waitForResponse((r) => r.request().method() === 'POST' && r.url().endsWith('/tarifas/tarifarios')),
      page.getByRole('button', { name: 'Publicar versión' }).click(),
    ])
    log('RESPONSE 2.º intento', res.status(), JSON.stringify(await res.json()))
    await page.getByText('ya tiene una versión siguiente publicada').waitFor()
    esperar(res.status() === 422, 'segunda publicación desde v1: 422 AP-CU34-07 explicado, sin texto crudo')
    esperar((await page.getByLabel('Nombre de la versión').inputValue()) === 'Tarifario general 2027', 'lo escrito se conserva tras el rechazo')
    esperar(sql("select count(*) from catalogo.tarifario where codigo='GENERAL'") === String(Number(antes) + 1), 'el rechazo no escribe nada')
    esperar(problemas.every((p) => p.startsWith('422 ') || p.includes('422')), `sólo el 422 esperado en red/consola: ${problemas.join(' | ')}`)
    await page.screenshot({ path: `${salida}/rechazo-07-escritorio-dark.png`, fullPage: true })
    await ctx.close()
  }
  // 4 · Read-only role: no «Nueva versión»; the real server also refuses the POST.
  {
    const { ctx, page } = await abrir(browser, { viewport: VIEWPORTS.escritorio, tema: 'light', token: tokens.soloLectura, permisos: ['AUDITORIA_LEER', 'AUDITOR_INTERNO'] })
    esperar((await page.getByRole('button', { name: 'Nueva versión' }).count()) === 0, 'AUDITORIA_LEER no ve «Nueva versión»')
    const r = await page.evaluate(async (t) => (await fetch('/api/v1/tarifas/tarifarios', { method: 'POST', headers: { Authorization: `Bearer ${t}`, 'Content-Type': 'application/json' }, body: '{}' })).status, tokens.soloLectura)
    esperar(r === 403, `el servidor rechaza el POST sin TARIFARIO_PUBLICAR (HTTP ${r})`)
    await ctx.close()
  }
} finally {
  await browser.close()
}
log(fallas.length ? `RESULTADO: ${fallas.length} FALLAS` : 'RESULTADO: TODO PASS')
process.exit(fallas.length ? 1 : 0)
