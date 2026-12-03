import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * REV-18 (segunda pasada) · ataques de la revisora a la sonda de EJEC-18c. **Backend simulado, declarado** (`page.route`,
 * datos SINTÉTICOS). «Producción» = el servidor responde 404 a TODO `/qr/simulador/**` y 200 a las consultas reales
 * de grupos (que en producción sí existen). Consola y red se registran SIN filtro.
 */
const GRUPO = '0e180000-0000-4000-8000-0000000000a1'
const GRUPOS = [{ grupoId: GRUPO, nombre: 'Grupo sintético', codigo: 'GRP-E18', estado: 'ACTIVO' }]
const DETALLE = {
  grupo: { ...GRUPOS[0], montoAporte: '250.00', moneda: 'BOB', periodicidad: 'MENSUAL', cuposTotales: 3, cuposOcupados: 1, fechaInicio: '2026-11-01' },
  cupos: [{ numero: 1, estado: 'OCUPADO', alias: 'Participante sintético A', estadoParticipante: 'ACTIVO', esOrganizador: true }],
}
const DIR = '../../.playwright/backoffice/visual/rev18b'

async function produccion(page: Page): Promise<{ consola: string[]; red: string[] }> {
  const consola: string[] = []
  const red: string[] = []
  page.on('console', (m) => consola.push(`${m.type()}: ${m.text()}`))
  page.on('request', (r) => {
    if (!/\.(js|css|mjs|woff2?|svg|png|ico)(\?|$)|@vite|@fs|node_modules/.test(r.url())) red.push(`${r.method()} ${r.url()} [desde ${new URL(page.url()).pathname}]`)
  })
  page.on('pageerror', (e) => consola.push(`pageerror: ${e.message}`))
  page.on('framenavigated', (f) => {
    if (f === page.mainFrame()) consola.push(`navego: ${f.url()}`)
  })
  await page.route(/\/qr\/simulador\//, (r) => r.fulfill({ status: 404, contentType: 'application/json', body: '{"codigo":"AP-GEN-404"}' }))
  await page.route(/\/grupos\/backoffice(\?|$)/, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(GRUPOS) }))
  await page.route(new RegExp(`/grupos/backoffice/${GRUPO}(\\?|$)`), (r) =>
    r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(DETALLE) }),
  )
  await page.setViewportSize({ width: 1280, height: 900 })
  await iniciarSesionDePrueba(page, ['ver:operacion', 'ver:grupos', 'ADMIN_PLATAFORMA'])
  return { consola, red }
}

test('A · producción, detalle del grupo: sin enlace; qué queda en consola y red', async ({ page }) => {
  const { consola, red } = await produccion(page)
  await navegarSinRecargar(page, `/grupos/${GRUPO}`)
  await expect(page.getByRole('heading', { name: 'Grupo sintético' })).toBeVisible()
  await expect(page.getByRole('link', { name: /simulados/ })).toHaveCount(0)
  console.log('REV18B-A red:\n  ' + red.join('\n  '))
  console.log('REV18B-A consola (sin filtro):\n  ' + consola.filter((c) => !/^(debug|info|log): .*(vite|HMR|Angular is running)/i.test(c)).join('\n  '))
})

test('B · R18-06 producción, ruta directa con traversal en ?grupo=: la sonda pega a otro endpoint 200 y la pantalla de prueba monta', async ({ page }) => {
  const { red, consola } = await produccion(page)
  const trampa = encodeURIComponent(`../../../grupos/backoffice/${GRUPO}?x=`)
  await navegarSinRecargar(page, `/operacion/pagos-simulados?grupo=${trampa}`)
  await expect.poll(() => page.title(), { message: 'la navegación termina (sale del tablero)' }).not.toBe('Tablero · AportaYa')
  await page.waitForLoadState('networkidle')
  const sondas = red.filter((r) => /grupos\/backoffice\/.*x=/.test(r))
  console.log('REV18B-B red:\n  ' + red.join('\n  '))
  console.log('REV18B-B url final: ' + page.url())
  console.log('REV18B-B main: ' + ((await page.locator('main').first().textContent()) ?? '').replace(/\s+/g, ' ').slice(0, 400))
  console.log('REV18B-B consola:\n  ' + consola.filter((c) => !/^(debug|info|log): .*(vite|HMR|Angular is running)/i.test(c)).join('\n  '))
  const titulo = await page.title()
  const montoLaDePrueba = await page.getByText('Entorno de prueba', { exact: false }).count()
  const noEncontrada = await page.getByRole('heading', { name: 'No encontramos esta página' }).count()
  console.log(`REV18B-B sondas-desviadas=${sondas.length} titulo="${titulo}" rotuloDePrueba=${montoLaDePrueba} noEncontrada=${noEncontrada}`)
  await page.screenshot({ path: `${DIR}/B-traversal-produccion.png`, fullPage: true, animations: 'disabled' })
  // R18-06 (REPRODUCCIÓN del defecto; invertir cuando se corrija): EJEC-18c promete que en producción la ruta directa
  // dice «no encontrada». Con `grupo` sin validar ni codificar, la sonda pega a /grupos/backoffice/{id} (200 en
  // producción) y la pantalla de prueba MONTA, con su rótulo, y revienta al leer `items`.
  expect(sondas.length, 'la sonda salió desviada a otro endpoint').toBeGreaterThan(0)
  expect(montoLaDePrueba, 'la pantalla de prueba montó en «producción»').toBeGreaterThan(0)
  expect(noEncontrada).toBe(0)
  expect(consola.some((c) => /TypeError/.test(c)), 'la pantalla revienta con TypeError').toBe(true)
})
