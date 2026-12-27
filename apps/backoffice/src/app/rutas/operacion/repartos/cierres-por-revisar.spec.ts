import type { HttpTestingController } from '@angular/common/http/testing'
import { ejemploDe } from '@aportaya/simulado'
import { beforeEach, describe, expect, it } from 'vitest'
import { boton, configurar, filasDe, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { CierresPorRevisar } from './cierres-por-revisar'
import type { CierrePorRevisar } from './dominio/cu215-cierres'

/** **UI contra HTTP simulado** de `listarCierresPorRevisar` (CU-215). Datos sintéticos con la forma del contrato. */
const BASE = (ejemploDe('nucleo-financiero', 'listarCierresPorRevisar', 'ok').cuerpo as { items: CierrePorRevisar[] }).items[0]!
const fila = (n: number, motivo: string, monto: string): CierrePorRevisar => ({
  ...BASE,
  cierreId: `21500000-0000-4000-8000-00000000001${n}`,
  motivo: motivo as CierrePorRevisar['motivo'],
  queda: { monto, moneda: 'BOB' as NonNullable<CierrePorRevisar['queda']>['moneda'] },
})
const ESPERA = fila(1, 'FALTA_EL_ASIENTO_DE_UNA_ENTREGA', '0.00')
const DEVUELTA = fila(3, 'FALTA_PAGAR_UNA_ENTREGA_DEVUELTA', '0.00')
const SOBRA = fila(2, 'QUEDA_PLATA_SIN_DUENO', '1250.50')

describe('CierresPorRevisar · [UI contra HTTP simulado] CU-215', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const pedido = () => http.expectOne((r) => r.url === `${GW}/contabilidad/cierres-de-grupos`)

  it('aceptado: una entrega devuelta dice que hay que pagarla de nuevo o confirmar de quién es', async () => {
    const f = await montar(CierresPorRevisar, ['TESORERIA_OPERAR'])
    await responder(f, pedido(), { items: [DEVUELTA] })
    for (const t of ['El banco devolvió una entrega: hay que pagarla de nuevo o confirmar de quién es', 'Todavía no se sabe']) expect(texto(f)).toContain(t)
  })

  it('aceptado: motivo en palabras e importe con moneda; donde falta el asiento no se inventa un cero', async () => {
    const f = await montar(CierresPorRevisar, ['TESORERIA_OPERAR'])
    const primera = pedido()
    expect(primera.request.method).toBe('GET')
    await responder(f, primera, { items: [ESPERA, SOBRA], proximo: SOBRA.cierreId })
    for (const t of ['Falta el asiento de una entrega', 'Todavía no se sabe', 'Quedó plata sin dueño', '1.250,50']) expect(texto(f)).toContain(t)
    expect(texto(f)).not.toContain('0,00')
    boton(f, 'Siguiente')!.click()
    const segunda = pedido()
    expect(segunda.request.params.get('despuesDe')).toBe(SOBRA.cierreId)
    await responder(f, segunda, { items: [] })
  })

  it('límite: sin grupos por revisar lo dice; error: 403 sin tabla y 500 sin el mensaje crudo', async () => {
    const f = await montar(CierresPorRevisar, ['TESORERIA_OPERAR'])
    await responder(f, pedido(), { items: [] })
    expect(texto(f)).toContain('No hay grupos por revisar.')
    f.componentInstance['l'].recargar()
    await responder(f, pedido(), { codigo: 'AP-X', mensaje: 'crudo', trazaId: 't' }, 500)
    expect(texto(f)).not.toContain('crudo')
    boton(f, 'Volver a intentar')!.click()
    await responder(f, pedido(), { codigo: 'AP-GW-403', mensaje: 'x', trazaId: 't' }, 403)
    expect(filasDe(f)).toBeNull()
  })
})
