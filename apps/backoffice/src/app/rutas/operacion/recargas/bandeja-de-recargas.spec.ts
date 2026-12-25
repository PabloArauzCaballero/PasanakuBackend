import type { HttpTestingController } from '@angular/common/http/testing'
import { DineroMonedaEnum } from 'clientes/angular/nucleo-financiero/model/dinero'
import { beforeEach, describe, expect, it } from 'vitest'
import { boton, configurar, filasDe, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { BandejaDeRecargas } from './bandeja-de-recargas'
import type { ItemRecarga } from './dominio/cu10-recargas'

/**
 * **UI contra HTTP simulado** (no prueba integración con `nucleo-financiero`; la integración real de `listarRecargas` está
 * en `CU10BandejaDeRecargasTest`). Datos SINTÉTICOS. Tres niveles: aceptado, límite y error.
 */
const URL = `${GW}/billetera/recargas`
const d = (monto: string): ItemRecarga['bruto'] => ({ monto, moneda: DineroMonedaEnum.Bob })
const FILA: ItemRecarga = {
  ordenRecargaId: 'aaaaaaaa-0000-4000-8000-000000000001',
  cuentaBilleteraId: 'aaaaaaaa-0000-4000-8000-000000000002',
  estado: 'PENDIENTE',
  medio: 'QR',
  bruto: d('500.00'),
  acreditara: d('495.00'),
  solicitadaEn: '2026-12-08T12:00:00Z',
  expiraEn: '2026-12-08T12:30:00Z',
  acreditadaEn: null,
}
const ACREDITADA: ItemRecarga = {
  ...FILA,
  ordenRecargaId: 'bbbbbbbb-0000-4000-8000-000000000001',
  estado: 'ACREDITADA',
  acreditadaEn: '2026-12-08T12:05:00Z',
}
const PAGINA = { items: [FILA, ACREDITADA], proximoFecha: '2026-12-08T11:00:00Z', proximoId: ACREDITADA.ordenRecargaId }
const VACIA = { items: [], proximoFecha: null, proximoId: null }

describe('BandejaDeRecargas · [UI contra HTTP simulado] CU-10', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const pedido = () => http.expectOne((r) => r.url === URL)

  it('aceptado: pide 10 sin cursor, pinta estado, monto y moneda, y Siguiente pide con (proximoFecha, proximoId)', async () => {
    const f = await montar(BandejaDeRecargas, ['RECARGA_VER'])
    const primera = pedido()
    expect(primera.request.params.get('limite')).toBe('10')
    expect(primera.request.params.has('despuesDeFecha')).toBe(false)
    await responder(f, primera, PAGINA)
    expect(filasDe<ItemRecarga>(f)).toEqual(PAGINA.items)
    expect(texto(f)).toContain('Bs')
    expect(texto(f)).toContain('ACREDITADA')
    expect(texto(f)).toContain('PENDIENTE')
    boton(f, 'Siguiente')!.click()
    const segunda = pedido()
    expect(segunda.request.params.get('despuesDeFecha')).toBe(PAGINA.proximoFecha)
    expect(segunda.request.params.get('despuesDeId')).toBe(PAGINA.proximoId)
    await responder(f, segunda, VACIA)
  })

  it('límite: bandeja vacía ⇒ lo explica, sin tabla ni error', async () => {
    const f = await montar(BandejaDeRecargas, ['RECARGA_VER'])
    await responder(f, pedido(), VACIA)
    expect(texto(f)).toContain('Todavía no hay recargas.')
    expect(texto(f)).toContain('Cuando alguien pida una recarga de saldo')
    expect(filasDe(f)).toBeNull()
  })

  it('error: 403 ⇒ «sin acceso», sin tabla ni mensaje crudo', async () => {
    const f = await montar(BandejaDeRecargas, ['RECARGA_VER'])
    await responder(f, pedido(), { codigo: 'AP-GW-403', mensaje: 'crudo', trazaId: 't' }, 403)
    expect(texto(f)).toContain('No tenés acceso a esta bandeja.')
    expect(filasDe(f)).toBeNull()
    expect(texto(f)).not.toContain('crudo')
  })

  it('error: 500 ⇒ error accionable con código de seguimiento; «Volver a intentar» repite el pedido', async () => {
    const f = await montar(BandejaDeRecargas, ['RECARGA_VER'])
    await responder(f, pedido(), { codigo: 'AP-GW-500', mensaje: 'crudo del backend', trazaId: 'traza-1' }, 500)
    expect(texto(f)).toContain('Recargas de saldo: no se pudo cargar la información.')
    expect(texto(f)).toContain('traza-1')
    expect(texto(f)).not.toContain('crudo del backend')
    boton(f, 'Volver a intentar')!.click()
    await responder(f, pedido(), PAGINA)
    expect(filasDe<ItemRecarga>(f)).toEqual(PAGINA.items)
  })
})
