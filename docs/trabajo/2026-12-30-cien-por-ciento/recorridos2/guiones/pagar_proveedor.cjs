/** Pagar a un proveedor desde el backoffice (TESORERIA), sobre la factura que dejo factura_aprobada.py. */
const fs = require('node:fs')
const { chromium } = require('playwright')
const { sesion, ir } = require('./sesion_backoffice.cjs')
let fallas = 0
const ver = (que, ok, dato = '') => { fallas += !ok; console.log(`${ok ? 'OK   ' : 'FALLA'} ${que} ${dato}`) }
const { numero } = JSON.parse(fs.readFileSync(`${process.env.CICLO_SECRETOS}/factura.json`, 'utf8'))
const capturas = process.env.CAPTURAS

;(async () => {
  const b = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  const s = await sesion(b, 'TESORERIA')
  const p = s.page
  await ir(p, '/contabilidad/compras')
  await p.getByRole('tab', { name: 'Facturas de proveedor' }).click()
  const fila = p.getByRole('row').filter({ hasText: numero })
  await fila.waitFor()
  await fila.getByRole('button', { name: /Registrar el pago/ }).click()
  const d = p.getByRole('dialog')
  const confirmar = d.getByRole('button', { name: `Registrar el pago de ${numero}` })
  const monto = d.getByRole('textbox', { name: /Monto a pagar/ })
  const comprobante = d.getByRole('textbox', { name: /omprobante|transferencia|cheque/i })
  const pagos = []
  p.on('response', (r) => { if (r.request().method() === 'POST' && /\/pagos$/.test(r.url())) pagos.push(r.status()) })
  const intentar = async (valor) => {
    await monto.fill(valor)
    await comprobante.fill(`CMP-${numero}`)
    if (await confirmar.isEnabled()) await confirmar.click()
    await p.waitForLoadState('networkidle')
    return (await d.locator('[role="alert"], .error, [aria-live]').allInnerTexts()).join(' ').replace(/\s+/g, ' ').trim()
  }
  const cero = await intentar('0.00')
  ver('importe cero: no paga y lo dice en el campo', pagos.length === 0 && cero.length > 0 && (await d.isVisible()), `«${cero.slice(0, 160)}»`)
  if (capturas) await p.screenshot({ path: `${capturas}/pago-cero.png` })
  const demas = await intentar('999.00')
  ver('pagar de mas: no paga y lo explica', !pagos.some((x) => x < 300) && (await d.isVisible()), `${pagos.join(',') || 'sin pedido'} «${demas.slice(0, 200)}»`)
  if (capturas) await p.screenshot({ path: `${capturas}/pago-de-mas.png` })
  await monto.fill('150.00')
  await confirmar.dblclick()
  await d.waitFor({ state: 'hidden' }).catch(async () => { console.log('dialogo:', (await d.innerText()).replace(/\s+/g, ' ').slice(0, 600), pagos, s.malas.slice(-4)); await p.screenshot({ path: `${capturas}/pago-trabado.png` }) })
  await p.waitForLoadState('networkidle')
  ver('pago del saldo con doble clic: un solo pago aceptado', pagos.filter((x) => x < 300).length === 1, `respuestas: ${pagos.join(',')}`)
  await fila.getByText(/Pagada/i).first().waitFor()
  ver('la factura queda Pagada en pantalla', true, (await fila.innerText()).replace(/\s+/g, ' ').slice(0, 160))
  if (capturas) await p.screenshot({ path: `${capturas}/pago-hecho.png` })
  console.log('consola:', s.consola.length, '· respuestas 5xx:', s.malas.filter((m) => m.startsWith('5')).length)
  console.log(fallas ? `FALLAS: ${fallas}` : 'TODO OK')
  await b.close()
  process.exit(fallas ? 1 : 0)
})()
