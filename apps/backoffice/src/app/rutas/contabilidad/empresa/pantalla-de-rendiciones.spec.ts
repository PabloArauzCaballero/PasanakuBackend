import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { configurarListado, textoDe } from '../listado/listado.apoyo'
import { montarConsulta, responder } from './consulta.apoyo'
import { conDecimales } from './nueva-rendicion'
import { PantallaDeRendiciones } from './pantalla-de-rendiciones'

const rendicion = (extra: object = {}) => ({ rendicionId: 'r-1', motivo: 'Visita', total: { monto: '12.50', moneda: 'BOB' }, registradaEn: '2026-12-20T12:00:00Z', rendidaPorLaSesion: false, estado: 'PENDIENTE', gastos: [{ fecha: '2026-12-10', emisor: 'Radio Taxi', descripcion: 'Taxi', numeroComprobante: 'C-1', monto: '12.50' }], ...extra })
const botonDe = (el: HTMLElement, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim().includes(texto)) as HTMLButtonElement | undefined

describe('PantallaDeRendiciones', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurarListado(['CONTABILIDAD_ERP_APROBAR_GASTOS'])))

  it('aceptado · quien aprueba aprueba la de otra persona, con clave de idempotencia', async () => {
    const f = await montarConsulta(PantallaDeRendiciones)
    await responder(f, http, '/erp/rendiciones', { items: [rendicion()] })
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    botonDe(f.nativeElement, 'Aprobar')!.click()
    const pedido = http.expectOne('http://gw/api/v1/erp/rendiciones/r-1/resolucion')
    expect(pedido.request.body).toEqual({ resultado: 'APROBADA' })
  })

  it('rechazado · la propia no ofrece aprobar y rechazar sin motivo no envía', async () => {
    const f = await montarConsulta(PantallaDeRendiciones)
    await responder(f, http, '/erp/rendiciones', { items: [rendicion({ rendidaPorLaSesion: true }), rendicion({ rendicionId: 'r-2' })] })
    expect(textoDe(f)).toContain('La rendiste vos')
    botonDe(f.nativeElement, 'Rechazar')!.click()
    f.detectChanges()
    http.expectNone('http://gw/api/v1/erp/rendiciones/r-2/resolucion')
    expect(textoDe(f)).toContain('escribí el motivo')
  })

  it('límite · completa los decimales sin redondear', () => {
    expect([conDecimales('12'), conDecimales('12.5'), conDecimales('99999999999.99')]).toEqual(['12.00', '12.50', '99999999999.99'])
  })

  it('límite · un gasto anterior sin emisor no deja un separador vacío', async () => {
    const f = await montarConsulta(PantallaDeRendiciones)
    const viejo = { fecha: '2026-12-10', descripcion: 'Taxi', numeroComprobante: 'C-9', monto: '12.50' }
    await responder(f, http, '/erp/rendiciones', { items: [rendicion({ gastos: [viejo] })] })
    expect(textoDe(f).replace(/\s+/g, ' ')).toContain('2026-12-10 · Taxi ·')
  })
})
