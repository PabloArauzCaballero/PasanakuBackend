/** QA_ENGINEER lee cifras en el tablero de sistemas, con OpenTelemetry arriba. Uso: node g8_sistemas.cjs QA_ENGINEER */
const { correr, ver, plano, captura, ir } = require('../../2026-12-31-final-recorridos/guiones/comun_pantalla.cjs')

async function cifras({ page }, cargo) {
  await ir(page, '/tablero/sistemas')
  await page.getByRole('heading', { level: 1, name: /[Ss]istemas/ }).waitFor()
  await page.locator('ap-esqueleto').first().waitFor({ state: 'detached' })
  await page.waitForLoadState('networkidle')
  const tarjetas = []
  for (const t of await page.locator('ap-tarjeta-kpi').all()) tarjetas.push(await plano(t))
  tarjetas.forEach((t) => console.log('      tarjeta:', t))
  ver('hay indicadores con cifra', tarjetas.some((t) => /\d/.test(t)), `${tarjetas.length} tarjetas`)
  const texto = await plano(page.locator('main').last())
  console.log('      pantalla:', texto.slice(0, 2500))
  ver('los endpoints de hoy se leen del colector', !/No pudimos leer el tráfico|Todavía nadie llamó/.test(texto))
  await page.screenshot({ path: `${process.env.CAPTURAS}/sistemas-completo-${cargo}.png`, fullPage: true })
  await captura(page, `sistemas-${cargo}`)
}

correr({ QA_ENGINEER: cifras })
