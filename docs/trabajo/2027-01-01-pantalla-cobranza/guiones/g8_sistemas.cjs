/** QA_ENGINEER lee cifras en el tablero de sistemas, con OpenTelemetry arriba. Uso: node g8_sistemas.cjs QA_ENGINEER */
const { correr, ver, plano, captura, ir } = require('../../2026-12-31-final-recorridos/guiones/comun_pantalla.cjs')

/** Abre el tablero desde la aplicacion: cada apertura es trafico real y vuelve a pedir los endpoints de hoy. */
async function abrir(page) {
  await ir(page, '/tablero')
  await ir(page, '/tablero/sistemas')
  await page.getByRole('heading', { level: 1, name: /[Ss]istemas/ }).waitFor()
  await page.locator('ap-esqueleto').first().waitFor({ state: 'detached' })
  await page.waitForLoadState('networkidle')
}

async function cifras({ page }, cargo) {
  const filas = () => page.getByRole('row').filter({ hasText: /\/api|\/\.well-known|\/[a-z]/ })
  const deServicio = (s) => filas().filter({ hasText: s }).count()
  // El colector recibe cada 30 s y `increase` pide dos muestras: se sigue usando la pantalla hasta que lo propio se cuenta.
  for (let vuelta = 0; vuelta < 48; vuelta++) {
    await abrir(page)
    if ((await deServicio('auditoria')) && (await deServicio('identidad')) && (await filas().count()) >= 3) break
    await page.waitForTimeout(5000)
  }
  const textos = []
  for (const f of await filas().all()) textos.push(await plano(f))
  textos.forEach((t) => console.log('      endpoint:', t))
  ver('el tablero muestra cifras de trafico por ruta', textos.filter((t) => /\d+ 5xx · \d+ 4xx [\d.,]+ ms/.test(t)).length >= 3, `${textos.length} filas`)
  ver('entre ellas, las de lo que se acaba de usar', textos.some((t) => t.startsWith('auditoria')) && textos.some((t) => t.startsWith('identidad')))
  console.log('      pantalla:', (await plano(page.locator('main').last())).slice(0, 2500))
  await page.screenshot({ path: `${process.env.CAPTURAS}/sistemas-completo-${cargo}.png`, fullPage: true })
  await captura(page, `sistemas-${cargo}`)
}

correr({ QA_ENGINEER: cifras })
