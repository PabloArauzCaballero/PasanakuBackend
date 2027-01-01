/** Los dos cargos de Cobranza levantan una restriccion desde su pantalla. Uso: node g7_cobranza.cjs <CARGO...> */
const { correr, ver, sql, plano, captura, ir } = require('../../2026-12-31-final-recorridos/guiones/comun_pantalla.cjs')
const { OPS } = require('../../2026-12-31-final-recorridos/guiones/sesion_backoffice.cjs')

const vigentes = () =>
  Number(sql("SELECT count(*) FROM garantia.lista_restriccion_interna WHERE retirado_en IS NULL AND motivo LIKE 'Precondicion sintetica _'"))

const ANCHOS = { movil: [390, 844], tablet: [768, 1024], escritorio: [1280, 900] }

/** La vista en los tres anchos y los dos temas; además anota si la página desborda a lo ancho. */
async function enTodas(page, nombre) {
  for (const tema of ['light', 'dark']) {
    for (const [ancho, [width, height]] of Object.entries(ANCHOS)) {
      // Con movimiento reducido el producto apaga sus transiciones: lo que se mide y se captura es el estado final.
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      await page.setViewportSize({ width, height })
      await page.waitForFunction((w) => window.innerWidth === w, width)
      await page.evaluate(() => new Promise((listo) => requestAnimationFrame(() => requestAnimationFrame(listo))))
      const desborde = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
      const quien = desborde <= 0 ? '' : await page.evaluate(() => [...document.querySelectorAll('body *')]
        .filter((e) => e.getBoundingClientRect().right > window.innerWidth + 1)
        .slice(0, 6).map((e) => `${e.tagName.toLowerCase()}.${e.getAttribute('class') ?? ''}`).join(' > '))
      ver(`${nombre} ${ancho} ${tema} sin desborde de la página`, desborde <= 0, `${desborde}px ${quien}`)
      await captura(page, `${nombre}-${ancho}-${tema}`)
    }
  }
  await page.emulateMedia({ colorScheme: 'light', reducedMotion: 'no-preference' })
  await page.setViewportSize({ width: 1280, height: 900 })
}

async function levantar({ page }, cargo) {
  const quien = sql(`SELECT id FROM identidad.usuario WHERE codigo_publico='${OPS[cargo].codigo}'`)
  const lecturas = () => Number(sql(`SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id='${quien}'`))
  const lecturasAntes = lecturas()
  const antes = vigentes()
  await ir(page, '/operacion/restricciones-de-cobranza')
  await page.getByRole('heading', { level: 1, name: 'Restricciones de cobranza' }).waitFor()
  const botones = page.getByRole('button', { name: /^Levantar, expediente/ })
  await botones.first().waitFor()
  const texto = await plano(page.locator('main').last())
  ver('la pantalla lista las restricciones vigentes', (await botones.count()) === antes, `botones ${await botones.count()} · base ${antes}`)
  ver('la que no tiene expediente no aparece', !texto.includes('sin expediente'))
  // Las dos deudas son vivas: la sembrada (EN_MORA, en su fila) y la del expediente que el fondo no cubrió.
  if (antes === 2) ver('la lista dice el importe de las dos deudas', texto.includes('510,00') && texto.includes('320,00'), texto.slice(-400))
  ver('nadie que deba figura sin deuda', !texto.includes('Sin deuda pendiente'))
  ver('la lectura deja rastro', lecturas() > lecturasAntes, `${lecturasAntes} -> ${lecturas()}`)
  await enTodas(page, `lista-${cargo}`)
  await botones.first().click()
  const dialogo = page.getByRole('dialog')
  const confirmar = dialogo.getByRole('button', { name: 'Levantar la restricción', exact: true })
  ver('sin motivo no se puede confirmar', await confirmar.isDisabled())
  const motivo = `Pago verificado en el recorrido ${cargo}`
  await dialogo.getByRole('textbox', { name: /Motivo del levantamiento/ }).fill(motivo)
  ver('el diálogo avisa que todavía debe', (await plano(dialogo)).includes('todavía tiene deuda pendiente'))
  await enTodas(page, `dialogo-${cargo}`)
  await confirmar.click()
  await dialogo.waitFor({ state: 'hidden' })
  await page.getByText(/levantada\./).waitFor()
  await page.waitForLoadState('networkidle')
  ver('queda levantada a nombre de quien la levanto', sql(`SELECT count(*) FROM garantia.lista_restriccion_interna
    WHERE retirado_por='${quien}' AND motivo_retiro='${motivo}' AND retirado_en IS NOT NULL`) === '1')
  ver('queda una vigente menos', vigentes() === antes - 1, `${antes} -> ${vigentes()}`)
  await captura(page, `hecho-${cargo}`)
}

correr({ COLLECTIONS_AGENT: levantar, COLLECTIONS_MANAGER: levantar })
