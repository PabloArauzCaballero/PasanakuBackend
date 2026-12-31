/** G2 · cumplimiento. Uso: node g2_cumplimiento.cjs <CARGO...> */
const { correr, ver, sql, plano, captura, ir } = require('./comun_pantalla.cjs')
const CASOS = 'cumplimiento.caso_investigacion_lft'

/** Abre un caso desde la primera alerta libre. */
async function abrir({ page }, cargo) {
  const antes = Number(sql(`SELECT count(*) FROM ${CASOS}`))
  await ir(page, '/cumplimiento/alertas')
  await page.getByRole('button', { name: /Abrir caso con la alerta/ }).first().click()
  const d = page.getByRole('dialog')
  await d.getByRole('textbox').fill('Caso sintetico abierto en el recorrido por cargo para revisar la operacion de ejemplo.')
  await d.getByRole('button', { name: 'Abrir el caso' }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  ver('el caso queda en la base', Number(sql(`SELECT count(*) FROM ${CASOS}`)) === antes + 1,
    sql(`SELECT codigo||' '||estado FROM ${CASOS} ORDER BY codigo DESC LIMIT 1`))
  await captura(page, `caso-abierto-${cargo}`)
}

/** Decide (descarta) el caso mas viejo sin decision que no abrio esta persona. */
async function decidir({ page }, cargo) {
  const codigo = sql(`SELECT codigo FROM ${CASOS} WHERE estado<>'CERRADO' ORDER BY codigo LIMIT 1`)
  await ir(page, '/cumplimiento/casos')
  await page.getByRole('button', { name: `Ver caso ${codigo}` }).or(page.getByRole('link', { name: `Ver caso ${codigo}` })).click()
  await page.waitForURL(/\/cumplimiento\/casos\/.+/)
  await page.waitForLoadState('networkidle')
  await page.getByRole('radio').first().check()
  await page.getByRole('textbox').first().fill('Revision sintetica: los movimientos de ejemplo no muestran nada inusual.')
  await page.getByRole('button', { name: /Confirmar/ }).click()
  const d = page.getByRole('dialog')
  await d.getByRole('radio', { name: 'Descartar' }).check()
  await d.getByRole('textbox').first().fill('Revision sintetica: los movimientos de ejemplo no muestran nada inusual.')
  await d.getByRole('button', { name: 'Registrar la decisión' }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const estado = sql(`SELECT estado||' '||coalesce(decision,'-') FROM ${CASOS} WHERE codigo='${codigo}'`)
  ver(`${codigo} queda decidido en la base`, /DESCARTAR/.test(estado), estado)
  await captura(page, `caso-decidido-${cargo}`)
}

correr({ ANALISTA_CUMPLIMIENTO: abrir, COMPLIANCE_ANALYST: abrir, OFICIAL_CUMPLIMIENTO: decidir, COMPLIANCE_MANAGER: decidir })
