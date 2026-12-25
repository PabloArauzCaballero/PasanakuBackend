import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { DineroMonedaEnum } from 'clientes/angular/nucleo-financiero/model/dinero'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { boton, configurar, filasDe, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { BandejaDeRetiros } from './bandeja-de-retiros'
import { type ItemRetiro, LecturaDeRetiros } from './dominio/cu11-retiros'

/**
 * **UI contra HTTP simulado** (no prueba integración con `nucleo-financiero`; la integración real de `listarRetiros` está en
 * `CU11BandejaDeRetirosTest`). Datos SINTÉTICOS. Tres niveles: aceptado, límite y error.
 */
const URL = `${GW}/billetera/retiros`
const d = (monto: string): ItemRetiro['neto'] => ({ monto, moneda: DineroMonedaEnum.Bob })
const VIEJO = {
  ordenRetiroId: 'aaaaaaaa-0000-4000-8000-000000000001',
  cuentaBilleteraId: 'aaaaaaaa-0000-4000-8000-000000000002',
  estado: 'EN_PROCESO',
  solicitado: d('100.00'),
  costo: d('5.00'),
  neto: d('95.00'),
  alerta: 'MONTO_ALTO',
  solicitadaEn: '2026-12-24T12:00:00Z',
  trabado: true,
} as ItemRetiro
const NUEVO = { ...VIEJO, ordenRetiroId: 'bbbbbbbb-0000-4000-8000-000000000001', estado: 'AUTORIZADA', alerta: undefined, trabado: false } as ItemRetiro
const PAGINA = { items: [VIEJO, NUEVO], trabados: 3, proximoFecha: '2026-12-24T13:00:00Z', proximoId: NUEVO.ordenRetiroId }
const VACIA = { items: [], trabados: 0, proximoFecha: null, proximoId: null }

describe('BandejaDeRetiros · [UI contra HTTP simulado] CU-11', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const pedido = () => http.expectOne((r) => r.url === URL)

  it('aceptado: pide los que están en curso, respeta el orden del servidor, marca el trabado y avisa cuántos hay', async () => {
    const f = await montar(BandejaDeRetiros, ['RETIRO_VER'])
    const primera = pedido()
    expect(primera.request.params.has('estado')).toBe(false)
    expect(primera.request.params.has('pedidoAntesDe')).toBe(false)
    await responder(f, primera, PAGINA)
    expect(filasDe<ItemRetiro>(f)).toEqual(PAGINA.items)
    expect(texto(f)).toContain('Hay 3 retiros que llevan más tiempo del normal.')
    expect(texto(f)).toContain('No lo pagues por otro lado')
    expect(texto(f).match(/Trabado/g)).toHaveLength(1)
    expect(texto(f)).toContain('En el banco')
    expect(texto(f)).toContain('Importe alto')
    // El identificador entero: es lo que se le pasa al banco.
    expect(texto(f)).toContain(VIEJO.ordenRetiroId)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    boton(f, 'Siguiente')!.click()
    const segunda = pedido()
    expect(segunda.request.params.get('despuesDeFecha')).toBe(PAGINA.proximoFecha)
    expect(segunda.request.params.get('despuesDeId')).toBe(PAGINA.proximoId)
    await responder(f, segunda, VACIA)
  })

  it('límite: no hay ninguno en curso ⇒ lo explica, sin aviso ni tabla', async () => {
    const f = await montar(BandejaDeRetiros, ['RETIRO_VER'])
    await responder(f, pedido(), VACIA)
    expect(texto(f)).toContain('No hay retiros en curso.')
    expect(texto(f)).toContain('elegí «Todos»')
    expect(texto(f)).not.toContain('más tiempo del normal')
    expect(filasDe(f)).toBeNull()
  })

  it('error: 403 ⇒ «sin acceso», sin tabla ni mensaje crudo', async () => {
    const f = await montar(BandejaDeRetiros, ['RETIRO_VER'])
    await responder(f, pedido(), { codigo: 'AP-GW-403', mensaje: 'crudo', trazaId: 't' }, 403)
    expect(texto(f)).toContain('No tenés acceso a esta bandeja.')
    expect(texto(f)).not.toContain('crudo')
  })

  it('error: 500 ⇒ error accionable con código de seguimiento, sin aviso viejo; «Volver a intentar» repite el pedido', async () => {
    const f = await montar(BandejaDeRetiros, ['RETIRO_VER'])
    await responder(f, pedido(), { codigo: 'AP-GW-500', mensaje: 'crudo del backend', trazaId: 'traza-1' }, 500)
    expect(texto(f)).toContain('Retiros de saldo: no se pudo cargar la información.')
    expect(texto(f)).toContain('traza-1')
    expect(texto(f)).not.toContain('más tiempo del normal')
    boton(f, 'Volver a intentar')!.click()
    await responder(f, pedido(), PAGINA)
    expect(filasDe<ItemRetiro>(f)).toEqual(PAGINA.items)
  })

  it('límite: la espera viaja como hora y queda fija al avanzar de página; otra espera la vuelve a calcular', async () => {
    const lectura = TestBed.runInInjectionContext(() => new LecturaDeRetiros())
    const leer = async (horas: string, cursor: { a: string; b: string } | null) => {
      const respuesta = lectura.pedir({ limite: 10, cursor, filtros: { estado: 'TODOS', esperaHoras: horas } })
      const p = pedido()
      p.flush(PAGINA)
      await respuesta
      expect(p.request.params.get('estado')).toBe('TODOS')
      return p.request.params.get('pedidoAntesDe')!
    }
    const primera = await leer('24', null)
    expect(Math.abs(Date.now() - 24 * 3_600_000 - Date.parse(primera))).toBeLessThan(5_000)
    expect(await leer('24', { a: 'x', b: 'y' })).toBe(primera)
    expect(Date.parse(await leer('1', null))).toBeGreaterThan(Date.parse(primera))
  })
})
