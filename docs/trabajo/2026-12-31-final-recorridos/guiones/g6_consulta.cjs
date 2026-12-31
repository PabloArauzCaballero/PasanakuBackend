/** G6 · cargos de consulta. Uso: node g6_consulta.cjs <CARGO...> */
const { correr, ver, sql, plano, captura, ir } = require('./comun_pantalla.cjs')
const principal = (page) => page.locator('main').last()

async function reporte({ page }, cargo) {
  const tabla = sql(`SELECT table_schema||'.'||table_name FROM information_schema.tables WHERE table_name ILIKE 'ejecucion%reporte%' LIMIT 1`)
  const antes = Number(sql(`SELECT count(*) FROM ${tabla}`))
  await ir(page, '/configuracion/reportes')
  await page.getByRole('row').filter({ hasText: 'CARTERA_EN_MORA' }).getByRole('button', { name: 'Ejecutar' }).click()
  const f = page.getByRole('region', { name: /Cartera en mora/ })
  for (const campo of await f.locator('input[type="date"]').all()) await campo.fill('2026-12-01')
  await f.locator('button[type="submit"]').click()
  await f.getByText(/[Hh]uella/).waitFor()
  await page.waitForLoadState('networkidle')
  ver('la ejecucion se muestra con su huella', true, (await plano(f)).slice(0, 140))
  ver('y queda en la base', Number(sql(`SELECT count(*) FROM ${tabla}`)) === antes + 1, `${tabla}: ${antes} -> ${sql(`SELECT count(*) FROM ${tabla}`)}`)
  await captura(page, `reporte-${cargo}`)
}

async function tablero({ page }, cargo) {
  const nombre = `Tablero sintetico ${Date.now() % 100000}`
  await ir(page, '/tablero/mios/nuevo')
  await page.getByRole('textbox', { name: /Nombre del tablero/ }).fill(nombre)
  await page.getByRole('button', { name: 'Agregar Dinero en custodia' }).click()
  await page.getByRole('button', { name: /^Guardar/ }).click()
  await page.waitForURL((u) => !u.pathname.endsWith('/nuevo'))
  await page.waitForLoadState('networkidle')
  const tabla = sql(`SELECT c.table_schema||'.'||c.table_name FROM information_schema.columns c WHERE c.table_name ILIKE '%tablero%' AND c.column_name='nombre' LIMIT 1`)
  ver('el tablero propio queda en la base', sql(`SELECT count(*) FROM ${tabla} WHERE nombre='${nombre}'`) === '1', tabla)
  await page.getByText(nombre).first().waitFor()
  ver('y se ve en pantalla', true)
  await captura(page, `tablero-${cargo}`)
}

async function catalogo({ page }, cargo) {
  await ir(page, '/tablero/catalogo-de-datos/identidad/rol')
  await page.getByRole('tab', { name: /Columnas/ }).or(page.getByRole('button', { name: /Columnas/ })).first().click()
  await page.getByText('clase_catalogo').first().waitFor()
  const n = sql(`SELECT count(*) FROM information_schema.columns WHERE table_schema='identidad' AND table_name='rol'`)
  ver('la ficha de identidad.rol muestra sus columnas', (await plano(principal(page))).includes('clase_catalogo'), `columnas en la base: ${n}`)
  await captura(page, `catalogo-${cargo}`)
}

async function sistemas({ page }, cargo) {
  await ir(page, '/tablero/sistemas')
  await page.getByRole('heading', { level: 1, name: /[Ss]istemas/ }).waitFor()
  await page.locator('ap-esqueleto').first().waitFor({ state: 'detached' })
  const texto = await plano(principal(page))
  ver('el tablero de sistemas pinta sus indicadores', /Latencia|Tráfico|Errores/.test(texto), texto.slice(0, 200))
  await captura(page, `sistemas-${cargo}`)
}

/** Que acciones le quedan a un cargo sin tarea en pantalla: el menu entero, tal cual. */
async function menu({ page }, cargo) {
  await ir(page, '/tablero')
  const rutas = await page.locator('aside a[href^="/"]').evaluateAll((as) => [...new Set(as.map((a) => a.getAttribute('href')))])
  console.log('      menu:', rutas.join(' ') || '(sin opciones)')
  if (cargo.startsWith('COLLECTIONS')) ver('ninguna pantalla de cobranza en su menu', !rutas.some((r) => /cobranza|mora|restric|aval/.test(r)))
  await captura(page, `menu-${cargo}`)
}

correr({ AUDITOR_INTERNO: reporte, AUDITOR_READONLY: reporte, EXECUTIVE_READONLY: tablero, DATA_QUALITY_ANALYST: catalogo,
  QA_ENGINEER: sistemas, MERCHANT_OPERATIONS: menu, COLLECTIONS_AGENT: menu, COLLECTIONS_MANAGER: menu })
