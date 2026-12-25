import type { HttpTestingController } from '@angular/common/http/testing'
import { ejemploDe } from '@aportaya/simulado'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, boton, configurar, filasDe, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { diasEsperando, type ReembolsoPorDevolver } from './dominio/cu19-por-devolver'
import { ReembolsosPorDevolver } from './reembolsos-por-devolver'

/** **UI contra HTTP simulado** de `listarReembolsosPorDevolver` (CU-19). Página del ejemplo generado del contrato (sintética). */
const URL = `${GW}/pagos/reembolsos/por-devolver`
const OK = ejemploDe('aportes', 'listarReembolsosPorDevolver', 'ok').cuerpo as { items: ReembolsoPorDevolver[]; proximoDespuesDe: string; proximoDespuesDeId: string }
const DIA = 86_400_000
const FILA: ReembolsoPorDevolver = { ...OK.items[0]!, canal: 'QR_INTEROPERABLE' as ReembolsoPorDevolver['canal'], aprobadoEn: new Date(Date.now() - 3 * DIA - 60_000).toISOString() }
const OTRA: ReembolsoPorDevolver = { ...FILA, reembolsoId: '22222222-2222-4222-8222-222222222222', canal: 'TRANSFERENCIA_BANCARIA' as ReembolsoPorDevolver['canal'] }
const VACIA = { items: [], proximoDespuesDe: null, proximoDespuesDeId: null }

describe('ReembolsosPorDevolver · [UI contra HTTP simulado] CU-19', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const pedido = () => http.expectOne((r) => r.url === URL)
  const l = (f: { componentInstance: ReembolsosPorDevolver }) => f.componentInstance['l']

  it('aceptado: dice hace cuánto espera, que falta devolver, y no ofrece ninguna acción sobre la plata', async () => {
    const f = await montar(ReembolsosPorDevolver, ['AUDITORIA_LEER'])
    const req = pedido()
    expect(req.request.params.keys()).toEqual(['limite'])
    await responder(f, req, { ...OK, items: [FILA] })
    expect(texto(f)).toContain('Hace 3 días')
    expect(texto(f)).toContain('La plata todavía no volvió a la persona.')
    expect(texto(f)).not.toMatch(/devuelto|devuelta/i)
    for (const accion of ['Devolver', 'Aprobar', 'Editar', 'Eliminar']) expect(boton(f, accion)).toBeUndefined()
  })

  it('aceptado: Siguiente va con las dos partes del cursor', async () => {
    const f = await montar(ReembolsosPorDevolver, ['AUDITORIA_LEER'])
    await responder(f, pedido(), OK)
    boton(f, 'Siguiente')!.click()
    const segunda = pedido()
    expect(segunda.request.params.get('despuesDe')).toBe(OK.proximoDespuesDe)
    expect(segunda.request.params.get('despuesDeId')).toBe(OK.proximoDespuesDeId)
    await responder(f, segunda, VACIA)
  })

  it('aceptado: el filtro por medio de pago trabaja sobre la página', async () => {
    const f = await montar(ReembolsosPorDevolver, ['AUDITORIA_LEER'])
    await responder(f, pedido(), { ...OK, items: [FILA, OTRA] })
    l(f).filtrar('canal', 'TRANSFERENCIA_BANCARIA')
    await asentar(f)
    expect(filasDe<ReembolsoPorDevolver>(f)).toEqual([OTRA])
  })

  it('límite: sin pendientes ⇒ vacío que explica cuándo aparece uno', async () => {
    const f = await montar(ReembolsosPorDevolver, ['AUDITORIA_LEER'])
    await responder(f, pedido(), VACIA)
    expect(texto(f)).toContain('No hay reembolsos por devolver.')
    expect(texto(f)).toContain('aparece acá hasta que la plata vuelva')
  })

  it('límite: la antigüedad son días enteros; recién aprobado, o con el reloj adelantado, es de hoy', () => {
    const ahora = Date.parse('2026-12-25T12:00:00Z')
    expect(diasEsperando('2026-12-24T12:00:01Z', ahora)).toBe(0)
    expect(diasEsperando('2026-12-24T12:00:00Z', ahora)).toBe(1)
    expect(diasEsperando('2026-12-25T12:05:00Z', ahora)).toBe(0)
  })

  it('error: 403 ⇒ dice quién la ve y no muestra tabla; 422 ⇒ error sin el mensaje crudo, con reintento', async () => {
    const f = await montar(ReembolsosPorDevolver, ['AUDITORIA_LEER'])
    await responder(f, pedido(), { codigo: 'AP-GW-403', mensaje: 'x', trazaId: 't' }, 403)
    expect(texto(f)).toContain('Esta lista la ven Tesorería y Auditoría.')
    expect(filasDe(f)).toBeNull()
    l(f).recargar()
    await responder(f, pedido(), { codigo: 'AP-CU19-08', mensaje: 'crudo', trazaId: 't19' }, 422)
    expect(texto(f)).not.toContain('crudo')
    boton(f, 'Volver a intentar')!.click()
    await responder(f, pedido(), OK)
    expect(filasDe<ReembolsoPorDevolver>(f)).toEqual(OK.items)
  })
})
