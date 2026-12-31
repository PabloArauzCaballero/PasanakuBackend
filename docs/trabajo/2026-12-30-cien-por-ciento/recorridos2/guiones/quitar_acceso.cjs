/** Quitar un acceso con la sesion abierta, todo desde la pantalla: ADMIN_PLATAFORMA revoca el cargo de TESORERIA#2. */
const { chromium } = require('playwright')
const { sesion, ir, codigo, OPS } = require('./sesion_backoffice.cjs')
let fallas = 0
const ver = (que, ok, dato = '') => { fallas += !ok; console.log(`${ok ? 'OK   ' : 'FALLA'} ${que} ${dato}`) }
const capturas = process.env.CAPTURAS

;(async () => {
  const b = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  const victima = await sesion(b, 'TESORERIA#2')
  await ir(victima.page, '/operacion/retiros-pendientes')
  await victima.page.getByRole('heading', { level: 1, name: /Retiros/ }).waitFor()
  ver('la persona de Tesoreria trabaja con su sesion abierta', victima.page.url().includes('retiros-pendientes'), await victima.page.locator('h1').innerText())
  const quien = await sesion(b, 'ADMIN_PLATAFORMA')
  const p = quien.page
  await ir(p, '/sistemas/accesos')
  const boton = p.getByRole('button', { name: `Revocar TESORERIA de Operador Sintetico TESORERIA#2` })
  await p.getByRole('button', { name: /^Revocar / }).first().waitFor()
  for (let i = 0; i < 12 && !(await boton.count()); i++) {
    const primero = await p.locator('table tbody tr').first().textContent()
    await p.getByRole('button', { name: 'Siguiente' }).click()
    // Se espera a que la pagina cambie de filas, no un tiempo fijo.
    await p.waitForFunction((t) => { const f = document.querySelector('table tbody tr'); return f?.querySelector('button') && f.textContent !== t }, primero)
  }
  ver('aparece la asignacion en Revision de accesos', (await boton.count()) === 1)
  await boton.click()
  const d = p.getByRole('dialog')
  const confirmar = d.getByRole('button', { name: 'Revocar acceso' })
  ver('sin motivo ni codigo no deja confirmar', await confirmar.isDisabled())
  await d.getByLabel(/Motivo/).fill('Cambio de puesto, caso sintetico')
  await d.getByLabel(/Código de 6 dígitos/).fill('000000')
  await confirmar.click()
  await p.waitForLoadState('networkidle')
  const errorCodigo = (await d.innerText()).replace(/\s+/g, ' ')
  ver('con un codigo equivocado no revoca y conserva el motivo', (await d.isVisible()) && (await d.getByLabel(/Motivo/).inputValue()).startsWith('Cambio'), quien.malas.at(-1))
  if (capturas) await p.screenshot({ path: `${capturas}/quitar-acceso-codigo-malo.png` })
  await d.getByLabel(/Código de 6 dígitos/).fill(await codigo('ADMIN_PLATAFORMA'))
  await confirmar.dblclick()
  await p.getByText('Revocación confirmada').waitFor()
  // `malas` empieza por el estado. Que el doble clic revoque una sola vez no se comprueba acá.
  const errores = quien.malas.filter((m) => /^\s*5\d\d /.test(m))
  ver('revoca, lo confirma en pantalla y sin errores del servidor', errores.length === 0)
  if (capturas) await p.screenshot({ path: `${capturas}/quitar-acceso-confirmado.png` })
  const antes = victima.malas.length
  const t0 = Date.now()
  await ir(victima.page, '/contabilidad/asientos')
  await victima.page.getByText('Tu sesión venció. Volvé a ingresar.').waitFor()
  const enlaces = await victima.page.locator('aside a[href^="/"]').count()
  ver('la siguiente pantalla dice que la sesion vencio, sin datos ni menu', enlaces <= 1, `en ${Date.now() - t0} ms, ${enlaces} enlaces de menu · ${victima.malas.slice(antes).join(', ')}`)
  if (capturas) await victima.page.screenshot({ path: `${capturas}/quitar-acceso-victima.png` })
  await ir(victima.page, '/operacion/retiros-pendientes')
  await victima.page.waitForURL(/\/ingreso/)
  ver('y la navegacion siguiente pide ingresar', victima.page.url().includes('/ingreso'), new URL(victima.page.url()).pathname)
  console.log(fallas ? `FALLAS: ${fallas}` : 'TODO OK')
  await b.close()
  process.exit(fallas ? 1 : 0)
})()
