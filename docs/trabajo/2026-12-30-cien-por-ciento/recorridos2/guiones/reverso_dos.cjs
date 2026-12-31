/** Operacion, limite: un reverso entre dos personas desde la pantalla (pide TESORERIA, autoriza RESPONSABLE_RIESGOS).
 *  Uso: node reverso_dos.cjs <asientoId> */
const { chromium } = require('playwright')
const { sesion, ir } = require('./sesion_backoffice.cjs')
let fallas = 0
const ver = (que, ok, dato = '') => { fallas += !ok; console.log(`${ok ? 'OK   ' : 'FALLA'} ${que} ${dato}`) }
const capturas = process.env.CAPTURAS
const texto = async (l) => (await l.innerText()).replace(/\s+/g, ' ')

;(async () => {
  const b = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  const tes = await sesion(b, 'TESORERIA')
  const p = tes.page
  const pedidos = []
  p.on('response', (r) => { if (r.request().method() === 'POST' && r.url().endsWith('/billetera/reversos')) pedidos.push(r.status()) })
  const abrirAsiento = async () => {
    await ir(p, `/contabilidad/asientos/${process.argv[2]}`)
    await p.locator('main a[href*="/contabilidad/operaciones/"]').first().click()
    await p.waitForURL(/\/contabilidad\/operaciones\//)
    await p.waitForLoadState('networkidle')
  }
  await abrirAsiento()
  await p.getByRole('button', { name: 'Pedir un reverso' }).click()
  const d = p.getByRole('dialog')
  await d.getByRole('combobox', { name: /Tipo/ }).or(d.getByRole('radio', { name: /Error operativo/i })).first().waitFor()
  const elegir = async () => {
    const radio = d.getByRole('radio', { name: /Error/i })
    if (await radio.count()) await radio.first().check()
    else await d.getByRole('combobox', { name: /Tipo/ }).selectOption({ index: 1 })
  }
  await elegir()
  await d.getByLabel(/Qué pasó/).fill('corto')
  await d.getByRole('button', { name: 'Pedir el reverso' }).click()
  await d.getByText('Contá qué pasó, con al menos 20 letras.').waitFor()
  ver('motivo corto: no pide y lo dice en el campo', pedidos.length === 0)
  await d.getByLabel(/Qué pasó/).fill('Prueba sintetica del recorrido entre dos personas')
  await d.getByRole('button', { name: 'Pedir el reverso' }).dblclick()
  await p.getByText('Falta que otra persona lo autorice').first().waitFor()
  ver('pide el reverso con doble clic: una sola solicitud', pedidos.filter((x) => x < 300).length === 1, `respuestas ${pedidos.join(',')}`)
  if (capturas) await p.screenshot({ path: `${capturas}/reverso-pedido.png` })
  await abrirAsiento()
  ver('pedirlo otra vez no se ofrece', (await p.getByRole('button', { name: 'Pedir un reverso' }).count()) === 0 || (await texto(p.locator('main'))).includes('Ya hay un reverso pedido'))
  await ir(p, '/operacion/por-autorizar')
  ver('quien pidio no tiene como autorizar', (await p.getByRole('button', { name: 'Autorizar' }).count()) === 0)

  const rie = await sesion(b, 'RESPONSABLE_RIESGOS')
  const q = rie.page
  const firmas = []
  q.on('response', (r) => { if (r.request().method() === 'POST' && r.url().endsWith('/autorizacion')) firmas.push(r.status()) })
  await ir(q, '/operacion/por-autorizar')
  await q.getByRole('button', { name: 'Autorizar' }).first().click()
  const c = q.getByRole('dialog')
  console.log('      dialogo:', (await texto(c)).slice(0, 200))
  await c.getByRole('button', { name: 'Autorizar' }).dblclick()
  await c.waitFor({ state: 'hidden' })
  await q.waitForLoadState('networkidle')
  ver('otra persona autoriza con doble clic: una sola autorizacion', firmas.filter((x) => x < 300).length === 1, `respuestas ${firmas.join(',')}`)
  if (capturas) await q.screenshot({ path: `${capturas}/reverso-autorizado.png` })
  await q.getByRole('button', { name: /Actualizar reversos/ }).click()
  await q.getByText('No hay reversos esperando.').waitFor()
  ver('la bandeja queda sin reversos esperando', true)
  await abrirAsiento()
  await p.getByText('No se puede pedir un reverso').waitFor()
  ver('ya devuelta: no se ofrece otro reverso', (await p.getByRole('button', { name: 'Pedir un reverso' }).count()) === 0, (await texto(p.locator('main'))).slice(-260, -60))
  console.log('respuestas 5xx:', [...tes.malas, ...rie.malas].filter((m) => m.startsWith('5')).length)
  console.log(fallas ? `FALLAS: ${fallas}` : 'TODO OK')
  await b.close()
  process.exit(fallas ? 1 : 0)
})()
