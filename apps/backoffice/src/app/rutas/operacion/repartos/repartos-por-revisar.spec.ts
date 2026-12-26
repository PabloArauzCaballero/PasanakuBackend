import type { HttpTestingController } from '@angular/common/http/testing'
import { ejemploDe } from '@aportaya/simulado'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, boton, configurar, filasDe, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import type { Reparto } from './dominio/cu215-repartos'
import { RepartosPorRevisar } from './repartos-por-revisar'

/** **UI contra HTTP simulado** de `listarRepartosPorRevisar` (CU-215). Datos sintéticos con la forma del contrato. */
const URL = `${GW}/contabilidad/repartos`
const BASE = (ejemploDe('nucleo-financiero', 'listarRepartosPorRevisar', 'ok').cuerpo as { items: Reparto[] }).items[0]!
const fila = (n: number, cambios: Partial<Reparto>): Reparto => ({
  ...BASE,
  repartoId: `21500000-0000-4000-8000-00000000000${n}`,
  estado: 'PENDIENTE' as Reparto['estado'],
  monto: { monto: '1250.00', moneda: 'BOB' as Reparto['monto']['moneda'] },
  ...cambios,
})
const BOLSA = fila(1, { tipo: 'COMPLETA_BOLSA' as Reparto['tipo'], motivoDeEspera: 'SIN_PLATA_EN_EL_GRUPO' as Reparto['motivoDeEspera'] })
const DEVOLUCION = fila(2, { tipo: 'DEVOLUCION' as Reparto['tipo'], motivoDeEspera: 'SIN_BILLETERA' as Reparto['motivoDeEspera'] })
const SIN_MOTIVO = fila(3, { tipo: 'DEVOLUCION' as Reparto['tipo'], motivoDeEspera: undefined })

describe('RepartosPorRevisar · [UI contra HTTP simulado] CU-215', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const pedido = () => http.expectOne((r) => r.url === URL)
  const l = (f: { componentInstance: RepartosPorRevisar }) => f.componentInstance['l']

  it('aceptado: concepto, importe con moneda y motivo en palabras; Siguiente va con despuesDe', async () => {
    const f = await montar(RepartosPorRevisar, ['TESORERIA_OPERAR'])
    const primera = pedido()
    expect(primera.request.method).toBe('GET')
    expect(primera.request.params.keys()).toEqual(['limite'])
    await responder(f, primera, { items: [BOLSA, DEVOLUCION, SIN_MOTIVO], proximo: DEVOLUCION.repartoId })
    expect(filasDe<Reparto>(f)).toHaveLength(3)
    for (const t of ['Completa la bolsa', 'Devolución por retiro', '1.250,00', 'No alcanza la plata del grupo', 'La persona no tiene billetera activa', 'Sale en la próxima corrida'])
      expect(texto(f)).toContain(t)
    expect(texto(f)).not.toContain('SIN_PLATA')
    boton(f, 'Siguiente')!.click()
    const segunda = pedido()
    expect(segunda.request.params.get('despuesDe')).toBe(DEVOLUCION.repartoId)
    await responder(f, segunda, { items: [] })
  })

  it('no ofrece ningún botón que mueva plata', async () => {
    const f = await montar(RepartosPorRevisar, ['TESORERIA_OPERAR'])
    await responder(f, pedido(), { items: [BOLSA] })
    const botones = [...(f.nativeElement as HTMLElement).querySelectorAll('button')].map((b) => `${b.textContent} ${b.getAttribute('aria-label') ?? ''}`)
    expect(botones.filter((b) => /pagar|acreditar|anular|ejecutar|editar|eliminar|confirmar/i.test(b))).toEqual([])
  })

  it('aceptado: el filtro por motivo separa lo que espera plata de lo que espera billetera', async () => {
    const f = await montar(RepartosPorRevisar, ['TESORERIA_OPERAR'])
    await responder(f, pedido(), { items: [BOLSA, DEVOLUCION] })
    l(f).filtrar('motivo', 'SIN_BILLETERA')
    await asentar(f)
    expect(filasDe<Reparto>(f)).toEqual([DEVOLUCION])
  })

  it('límite: sin pagos esperando lo dice y explica por qué', async () => {
    const f = await montar(RepartosPorRevisar, ['TESORERIA_OPERAR'])
    await responder(f, pedido(), { items: [] })
    expect(texto(f)).toContain('No hay pagos esperando.')
  })

  it('error: 403 ⇒ sin acceso y sin tabla; 500 ⇒ accionable, sin el mensaje crudo', async () => {
    const f = await montar(RepartosPorRevisar, [])
    await responder(f, pedido(), { codigo: 'AP-GW-403', mensaje: 'x', trazaId: 't' }, 403)
    expect(filasDe(f)).toBeNull()
    l(f).recargar()
    await responder(f, pedido(), { codigo: 'AP-X', mensaje: 'crudo', trazaId: 'traza-215' }, 500)
    expect(texto(f)).not.toContain('crudo')
    boton(f, 'Volver a intentar')!.click()
    await responder(f, pedido(), { items: [BOLSA] })
    expect(filasDe<Reparto>(f)).toHaveLength(1)
  })
})
