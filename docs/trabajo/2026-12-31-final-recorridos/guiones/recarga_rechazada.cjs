/** Matriz · «Cargar con QR: rechazada» por pantalla: la persona pide una recarga en la app web (390x844) y un operador la
 *  rechaza desde «Pagos simulados» del backoffice. La app se sirve en 4400 (ver ../REPORTE.md). */
const fs = require('node:fs')
const { chromium } = require('playwright')
const { ver, sql, plano, captura, ir, sesion } = require('./comun_pantalla.cjs')
const TEL = '71000003'
const billetera = `(SELECT c.id FROM nucleo_financiero.cuenta_billetera c JOIN identidad.usuario u ON u.id=c.usuario_id
  WHERE u.codigo_publico='USR000003' AND c.estado='ACTIVA' LIMIT 1)`
const saldo = () => sql(`SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE id=${billetera}`)
const asientos = () => sql('SELECT count(*) FROM nucleo_financiero.asiento_contable')

;(async () => {
  const navegador = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  const app = await navegador.newPage({ viewport: { width: 390, height: 844 }, locale: 'es-BO', colorScheme: process.env.TEMA || 'light' })
  const tema = process.env.TEMA || 'light'
  const tocar = async (nombre) => {
    await app.getByRole('button', { name: nombre }).first().click()
    await app.waitForTimeout(2500) // Flutter web no avisa cuando termina de pintar la siguiente pantalla
  }
  const escribir = async (nombre, texto) => {
    await app.getByRole('textbox', { name: nombre }).click()
    await app.waitForTimeout(800)
    await app.keyboard.type(texto, { delay: 40 })
  }
  const mirar = async (nombre) => {
    const arbol = await app.locator('body').ariaSnapshot()
    console.log(`--- ${nombre}\n${arbol}`)
    await captura(app, `${nombre}-${tema}`)
    return arbol
  }
  await app.goto('http://localhost:4400/', { waitUntil: 'networkidle', timeout: 90000 })
  await app.locator('flt-semantics-placeholder').evaluate((e) => e.click())
  await tocar('Ya tengo cuenta')
  await escribir('Celular', TEL)
  await escribir('Contraseña', fs.readFileSync(`${process.env.CICLO_SECRETOS}/clave_dev`, 'utf8'))
  await tocar('Ingresar')
  await app.getByRole('button', { name: 'Cargar', exact: true }).waitFor()
  if (await app.getByRole('button', { name: 'Cerrar el tutorial' }).count()) await tocar('Cerrar el tutorial')
  const antes = { saldo: saldo(), asientos: asientos() }
  await tocar('Cargar')
  await tocar('Bs 50 Bs 50')
  await tocar('Ver cuánto se acredita')
  await tocar('Generar QR')
  await mirar('recarga-esperando')
  const orden = sql(`SELECT id FROM nucleo_financiero.orden_recarga WHERE cuenta_billetera_id=${billetera} AND estado='PENDIENTE' ORDER BY expira_en DESC LIMIT 1`)
  ver('la orden queda pendiente en la base', orden !== '')

  const op = await sesion(navegador, 'TESORERIA')
  await ir(op.page, '/operacion/pagos-simulados')
  const recargas = op.page.getByRole('radio', { name: /Recargas/ }).or(op.page.getByRole('tab', { name: /Recargas/ })).or(op.page.getByRole('button', { name: /^Recargas/ }))
  if (await recargas.count()) await recargas.first().click()
  await op.page.getByRole('button', { name: `Rechazar recarga ${orden.slice(0, 8)}` }).click()
  await op.page.getByText(/quedó rechazada/).waitFor()
  ver('el operador lee que quedó rechazada y que no se sumó nada', true, await plano(op.page.getByText(/quedó rechazada/).first()))
  await captura(op.page, 'operador-rechaza-recarga')

  await app.getByText(/No pudimos acreditar esta recarga/).first().waitFor({ timeout: 90000 }).catch(() => undefined)
  const arbol = await mirar('recarga-rechazada')
  // El texto es el de `TextosDeRecarga.recargaRechazada`.
  ver('la persona lee en la app que la recarga no se acreditó y qué hacer', /No pudimos acreditar esta recarga/.test(arbol) && /Recargar mi billetera/.test(arbol))
  const estado = sql(`SELECT estado||' transaccion='||coalesce(transaccion_id::text,'ninguna') FROM nucleo_financiero.orden_recarga WHERE id='${orden}'`)
  ver('la orden queda RECHAZADA sin transaccion', estado === 'RECHAZADA transaccion=ninguna', estado)
  ver('el saldo no cambia', saldo() === antes.saldo, `${antes.saldo} -> ${saldo()}`)
  ver('no hay asiento nuevo', asientos() === antes.asientos, `${antes.asientos} -> ${asientos()}`)
  await navegador.close()
})().catch((e) => {
  console.log('FALLA', String(e.message).split('\n')[0])
  process.exit(1)
})
