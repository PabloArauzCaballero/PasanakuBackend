import { expect, test, type Browser, type Page } from '@playwright/test'
import { permisosDeCargo } from './apoyo/cargos'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-173 y CU-174 · la plata trabada se resuelve de punta a punta desde la pantalla, con los cargos de la semilla: una persona de
 * Tesorería propone, otra rechaza, se propone de nuevo y se aprueba. **Red simulada, declarada**: un doble con memoria que rechaza
 * lo mismo que los servicios; a ellos los prueban `CU173ResolucionEntreDosPersonasTest` y `CU174ResolucionEntreDosPersonasTest`.
 */
const ID = 'eeeeeeee-0000-4000-8000-000000000001'
const ORIGENES = [
  { pestana: 'Cuotas', ruta: '/pagos/sin-aplicar', accion: 'APLICAR_A_LA_CUOTA', texto: 'Acreditarlo a la cuota', fila: { motivo: 'CUOTA_CERRADA', recibidoEn: '2026-12-25T12:00:00Z', sePuedeAplicar: true } },
  { pestana: 'Recargas', ruta: '/billetera/recargas-sin-acreditar', accion: 'ACREDITAR', texto: 'Sumarla al saldo', fila: { motivo: 'IMPORTE_DISTINTO', ordenId: ID, pagadaEn: '2026-12-24T12:00:00Z', recibidaEn: '2026-12-25T12:00:00Z' } },
] as const
type Origen = (typeof ORIGENES)[number]
type Propuesta = { id: string; accion: string; motivo: string; propuestaPor: string; propuestaEn: string }
type Mundo = { propuesta?: Propuesta; propuestas: number; resuelto: boolean; actos: string[] }

async function entrar(browser: Browser, mundo: Mundo, o: Origen, cargo: string, sujeto: string): Promise<Page> {
  const page = await (await browser.newContext({ baseURL: 'http://127.0.0.1:4300' })).newPage()
  await page.route((u) => u.pathname.includes('/pagos/sin-aplicar') || u.pathname.includes('/billetera/recargas-sin-acreditar'), async (r) => {
    const camino = new URL(r.request().url()).pathname
    if (!camino.includes(o.ruta)) return r.fulfill({ json: { items: [] } })
    if (r.request().method() === 'GET') {
      const fila = { id: ID, monto: { monto: '500.00', moneda: 'BOB' }, referencia: 'QR-DEMO-0001', estado: 'PENDIENTE', ...o.fila, ...(mundo.propuesta ? { propuesta: mundo.propuesta } : {}) }
      return r.fulfill({ json: { items: mundo.resuelto ? [] : [fila] } })
    }
    const acto = camino.slice(camino.indexOf(o.ruta) + o.ruta.length)
    mundo.actos.push(acto)
    if (acto === `/${ID}/resoluciones`) {
      const { accion, motivo } = r.request().postDataJSON() as { accion: string; motivo: string }
      mundo.propuesta = { id: `propuesta-${++mundo.propuestas}`, accion, motivo, propuestaPor: sujeto, propuestaEn: '2026-12-25T13:00:00Z' }
      return r.fulfill({ status: 201, json: mundo.propuesta })
    }
    if (mundo.propuesta?.propuestaPor === sujeto) return r.fulfill({ status: 422, json: { codigo: 'AP-CU173-03', mensaje: 'x' } })
    mundo.resuelto = acto.endsWith('/aprobacion')
    mundo.propuesta = undefined
    return r.fulfill({ status: 204 })
  })
  await iniciarSesionDePrueba(page, permisosDeCargo(cargo), cargo, sujeto)
  await navegarSinRecargar(page, '/operacion/pagos-sin-aplicar')
  return page
}
const abrirPestana = (page: Page, o: Origen) => page.getByRole('tab', { name: o.pestana }).click()
const boton = (page: Page, nombre: string) => page.getByRole('button', { name: nombre, exact: true })

for (const o of ORIGENES) {
  test(`${o.pestana}: TESORERIA propone, FINANCE_MANAGER rechaza y después aprueba`, async ({ browser }) => {
    const mundo: Mundo = { propuestas: 0, resuelto: false, actos: [] }
    const una = await entrar(browser, mundo, o, 'TESORERIA', 'persona-1')
    const otra = await entrar(browser, mundo, o, 'FINANCE_MANAGER', 'persona-2')
    const proponer = async (motivo: string) => {
      await abrirPestana(una, o)
      await boton(una, 'Proponer').click()
      const d = una.getByRole('dialog')
      await d.getByText(o.texto).click()
      await d.getByLabel('Por qué').fill(motivo)
      await d.getByRole('button', { name: 'Enviar a revisión' }).click()
      await expect(d).toHaveCount(0)
      await expect(boton(una, 'Proponer')).toHaveCount(0)
      await expect(boton(una, 'Aprobar'), 'quien propuso no aprueba').toHaveCount(0)
    }
    /** La otra persona vuelve a entrar a la bandeja: ve lo que se propuso recién. */
    const volver = async () => {
      await navegarSinRecargar(otra, '/tablero')
      await expect(otra.getByRole('heading', { level: 1, name: /Pagos sin aplicar/ })).toHaveCount(0)
      await navegarSinRecargar(otra, '/operacion/pagos-sin-aplicar')
      await abrirPestana(otra, o)
    }

    await proponer('Revisé el extracto y el ingreso está')
    await volver()
    await boton(otra, 'Rechazar').click()
    await otra.getByRole('dialog').getByLabel('Por qué no').fill('Falta el comprobante')
    await otra.getByRole('dialog').getByRole('button', { name: 'Rechazar' }).click()
    await expect(otra.getByRole('dialog')).toHaveCount(0)

    await navegarSinRecargar(una, '/tablero')
    await expect(una.getByRole('heading', { level: 1, name: /Pagos sin aplicar/ })).toHaveCount(0)
    await navegarSinRecargar(una, '/operacion/pagos-sin-aplicar')
    await proponer('Ahora sí, con el comprobante adjunto')
    await volver()
    await boton(otra, 'Aprobar').click()
    await otra.getByRole('dialog').getByRole('button', { name: 'Aprobar y ejecutar' }).click()
    await expect(otra.getByRole('dialog')).toHaveCount(0)
    await expect(otra.getByText('QR-DEMO-0001')).toHaveCount(0)
    expect(mundo.actos).toEqual([`/${ID}/resoluciones`, '/resoluciones/propuesta-1/rechazo', `/${ID}/resoluciones`, '/resoluciones/propuesta-2/aprobacion'])
  })
}

test('CONTABILIDAD la ve y no la resuelve; OPERATIONS_MANAGER no entra', async ({ browser }) => {
  const mundo: Mundo = { propuestas: 0, resuelto: false, actos: [] }
  const conta = await entrar(browser, mundo, ORIGENES[0], 'CONTABILIDAD', 'persona-3')
  await expect(conta.getByText('QR-DEMO-0001').first()).toBeVisible()
  await expect(boton(conta, 'Proponer')).toHaveCount(0)
  const operaciones = await entrar(browser, mundo, ORIGENES[0], 'OPERATIONS_MANAGER', 'persona-4')
  await expect(operaciones).toHaveURL(/\/tablero$/)
})
