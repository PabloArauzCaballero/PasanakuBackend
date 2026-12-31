/** Matriz · «Entrega del turno: errores» por pantalla. La entrega la rechaza el banco SIMULADO de `entregas` por importe
 *  (configurado solo en la pila: ver ../evidencia/h2-entrega-rechazada.txt). Uso: TEL=<celular> node entrega_rechazada.cjs */
const fs = require('node:fs')
const { chromium } = require('playwright')
const { ver, captura, ir, sesion, plano } = require('./comun_pantalla.cjs')

;(async () => {
  const navegador = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  for (const tema of ['light', 'dark']) {
    const app = await navegador.newPage({ viewport: { width: 390, height: 844 }, locale: 'es-BO', colorScheme: tema })
    const tocar = async (nombre) => {
      await app.getByRole('button', { name: nombre }).first().click()
      await app.waitForTimeout(3000) // Flutter web no avisa cuando termina de pintar la siguiente pantalla
    }
    const escribir = async (nombre, texto) => {
      await app.getByRole('textbox', { name: nombre }).click()
      await app.waitForTimeout(800)
      await app.keyboard.type(texto, { delay: 40 })
    }
    const arbol = async (nombre) => {
      const a = await app.locator('body').ariaSnapshot()
      console.log(`--- ${nombre}-${tema}\n${a}`)
      await captura(app, `${nombre}-${tema}`)
      return a
    }
    await app.goto('http://localhost:4400/', { waitUntil: 'networkidle', timeout: 90000 })
    await app.locator('flt-semantics-placeholder').evaluate((e) => e.click())
    await tocar('Ya tengo cuenta')
    await escribir('Celular', process.env.TEL)
    await escribir('Contraseña', fs.readFileSync(`${process.env.CICLO_SECRETOS}/clave_dev`, 'utf8'))
    await tocar('Ingresar')
    if (await app.getByRole('button', { name: 'Cerrar el tutorial' }).count()) await tocar('Cerrar el tutorial')
    await tocar(/Ver mis grupos/)
    await tocar(/Grupo Ciclo central/)
    await tocar('Cobrar mi turno')
    const cobro = await arbol('cobro-rechazado')
    ver('el cobro dice que no se pudo enviar y que la plata sigue guardada', /No pudimos enviar tu entrega/.test(cobro) && /sigue guardado para vos/.test(cobro))
    ver('ya no dice «Lista para recibir» y ofrece cambiar la cuenta', !/Lista para recibir/.test(cobro) && /Cambiar/.test(cobro))
    await app.mouse.move(195, 500)
    await app.mouse.wheel(0, 500)
    await app.waitForTimeout(1500)
    await captura(app, `cobro-rechazado-abajo-${tema}`)
    await tocar('Volver')
    await app.close()
  }
  if (process.env.SIN_BACKOFFICE !== '1') {
    const op = await sesion(navegador, 'TESORERIA')
    await ir(op.page, '/operacion/desembolsos')
    const fila = op.page.getByRole('row').filter({ hasText: 'CUENTA_CERRADA' }).first()
    await fila.waitFor()
    ver('el operador ve la entrega rechazada con el codigo del banco', /Rechazada/.test(await plano(fila)), await plano(fila))
    await captura(op.page, 'desembolso-rechazado')
  }
  await navegador.close()
})().catch((e) => {
  console.log('FALLA', String(e.message).split('\n')[0])
  process.exit(1)
})
