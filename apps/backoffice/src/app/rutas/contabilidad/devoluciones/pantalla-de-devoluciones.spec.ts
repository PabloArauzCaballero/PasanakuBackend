import type { HttpTestingController } from '@angular/common/http/testing'
import { describe, expect, it } from 'vitest'
import { textosPorAutorizar } from '../../operacion/por-autorizar/textos'
import { abrir, boton, enlaces, id, LECTOR } from '../listado/libro.apoyo'
import { reembolso, reverso } from './devoluciones.apoyo'

const RUTA = '/contabilidad/devoluciones'
const reversos = (http: HttpTestingController) => http.expectOne((r) => r.url === 'http://gw/api/v1/billetera/reversos')
const reembolsos = (http: HttpTestingController) => http.expectOne((r) => r.url === 'http://gw/api/v1/pagos/reembolsos')

describe('Devoluciones · [UI contra HTTP simulado] CU-14 y CU-19', () => {
  it('un reverso hecho lleva a su cuota y a su asiento; el pendiente dice hace cuánto espera y por qué no se puede', async () => {
    const { http, el, asentar } = await abrir(RUTA)
    reversos(http).flush({
      items: [
        reverso(1, { estado: 'EJECUTADA', obligacionId: id(51), transaccionReversoId: id(61), resueltaPor: id(702), resueltaEn: '2026-12-11T12:00:00Z' }),
        reverso(2, { impedimento: 'CUOTA_CON_QR' }),
        reverso(3, { estado: 'EJECUTADA', solicitadaPor: null, restitucionPendiente: true }),
      ],
    })
    reembolsos(http).flush({ items: [] })
    await asentar()
    const [hecho, pendiente, viejo] = [...el().querySelectorAll('tbody tr')] as HTMLElement[]
    expect(enlaces(hecho!)).toEqual([`/contabilidad/operaciones/APORTE/${id(51)}`, `/contabilidad/operaciones/MOVIMIENTO/${id(61)}`])
    expect(hecho!.textContent).toContain('Error operativo')
    expect(enlaces(pendiente!)).toEqual([`/contabilidad/operaciones/MOVIMIENTO/${id(102)}`])
    expect(pendiente!.textContent).toMatch(/Hace \d+ días|Desde hoy|Hace 1 día/)
    expect(pendiente!.textContent).toContain(textosPorAutorizar.impedimentos.CUOTA_CON_QR)
    expect(viejo!.textContent).toContain('No quedó registrado')
    expect(viejo!.textContent).toContain('quedó una deuda')
    expect(boton(el(), 'Autorizar')).toBeUndefined()
  })

  it('un reembolso lleva a su asiento solo si pasó por la billetera; si no, dice que no lo tiene', async () => {
    const { http, el, asentar } = await abrir(RUTA)
    reversos(http).flush({ items: [] })
    reembolsos(http).flush({ items: [reembolso(1), reembolso(2, { porLaBilletera: false }), reembolso(3, { estado: 'RECHAZADO', motivoRechazo: 'El pago estaba bien.' })] })
    await asentar()
    const [conAsiento, sinAsiento, rechazado] = [...el().querySelectorAll('tbody tr')] as HTMLElement[]
    expect(enlaces(conAsiento!)).toEqual([`/contabilidad/operaciones/APORTE/${id(301)}`, `/contabilidad/operaciones/REEMBOLSO/${id(1)}`])
    expect(enlaces(sinAsiento!)).toEqual([`/contabilidad/operaciones/APORTE/${id(302)}`])
    expect(sinAsiento!.textContent).toContain('todavía no deja asiento')
    expect(rechazado!.textContent).toContain('El pago estaba bien.')
    expect(enlaces(rechazado!)).toHaveLength(1)
  })

  it('si un servicio falla, el otro se ve igual y se puede reintentar', async () => {
    const { http, el, asentar } = await abrir(RUTA)
    reversos(http).flush({ codigo: 'X', mensaje: 'crudo', trazaId: 'traza-9' }, { status: 500, statusText: 'x' })
    reembolsos(http).flush({ items: [reembolso(1)] })
    await asentar()
    expect(el().textContent).toContain('No pudimos cargar los reversos.')
    expect(el().textContent).not.toContain('crudo')
    expect(el().querySelectorAll('tbody tr')).toHaveLength(1)
    boton(el(), 'Volver a intentar')!.click()
    reversos(http).flush({ items: [reverso(1)] })
    await asentar()
    expect(el().querySelectorAll('tbody tr')).toHaveLength(2)
  })

  it('el estado se filtra en el servidor y el vacío ofrece ver todos; la página siguiente lleva el cursor entero', async () => {
    const { http, el, asentar } = await abrir(RUTA)
    reembolsos(http).flush({ items: [] })
    reversos(http).flush({ items: [reverso(1)], proximoAntesDe: '2026-12-10T12:00:00Z', proximoAntesDeId: id(1) })
    await asentar()
    boton(el(), 'Siguiente')!.click()
    const segunda = reversos(http)
    expect([segunda.request.params.get('antesDe'), segunda.request.params.get('antesDeId')]).toEqual(['2026-12-10T12:00:00Z', id(1)])
    segunda.flush({ items: [reverso(2)] })
    await asentar()

    const estado = el().querySelector('select')!
    estado.value = 'CADUCADA'
    estado.dispatchEvent(new Event('change'))
    await asentar()
    const filtrada = reversos(http)
    expect(filtrada.request.params.get('estado')).toBe('CADUCADA')
    expect(filtrada.request.params.has('antesDe')).toBe(false)
    filtrada.flush({ items: [] })
    await asentar()
    expect(el().textContent).toContain('No hay ninguno en este estado.')
    boton(el(), 'Ver todos')!.click()
    await asentar()
    expect(reversos(http).request.params.has('estado')).toBe(false)
  })

  it('solo entra quien lee el libro; a autorizar lleva solo a quien puede', async () => {
    const ajeno = await abrir(RUTA, ['CONTABILIDAD_ERP_COBRAR', 'REVERSO_AUTORIZAR'])
    ajeno.http.expectNone(() => true)
  })

  it('sin el permiso de pedir no explica cómo se pide', async () => {
    const { http, el, asentar } = await abrir(RUTA, LECTOR)
    http.match(() => true).forEach((p) => p.flush({ items: [] }))
    await asentar()
    expect(el().textContent).not.toContain('Pedir un reverso')
    expect(enlaces(el())).not.toContain('/operacion/por-autorizar')
    expect(el().textContent).toContain('Todavía no se pidió ningún reverso.')
  })
})
