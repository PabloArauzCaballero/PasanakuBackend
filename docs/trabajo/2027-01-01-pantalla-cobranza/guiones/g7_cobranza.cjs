/** Los dos cargos de Cobranza levantan una restriccion desde su pantalla. Uso: node g7_cobranza.cjs <CARGO...> */
const { correr, ver, sql, plano, captura, ir } = require('../../2026-12-31-final-recorridos/guiones/comun_pantalla.cjs')
const { OPS } = require('../../2026-12-31-final-recorridos/guiones/sesion_backoffice.cjs')

const vigentes = () =>
  Number(sql("SELECT count(*) FROM garantia.lista_restriccion_interna WHERE retirado_en IS NULL AND motivo LIKE 'Precondicion sintetica _'"))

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
  ver('la lectura deja rastro', lecturas() > lecturasAntes, `${lecturasAntes} -> ${lecturas()}`)
  await captura(page, `lista-${cargo}`)
  await botones.first().click()
  const dialogo = page.getByRole('dialog')
  const confirmar = dialogo.getByRole('button', { name: 'Levantar la restricción', exact: true })
  ver('sin motivo no se puede confirmar', await confirmar.isDisabled())
  const motivo = `Pago verificado en el recorrido ${cargo}`
  await dialogo.getByRole('textbox', { name: /Motivo del levantamiento/ }).fill(motivo)
  await captura(page, `dialogo-${cargo}`)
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
