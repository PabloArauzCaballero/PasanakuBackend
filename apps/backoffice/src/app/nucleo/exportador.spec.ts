import { HttpErrorResponse, provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { Exportador, type ExportacionSolicitada, type PedidoDeExportacion } from './exportador'
import { GATEWAY } from './gateway'
import { Sesion } from './sesion'

/**
 * SIMULACION-65 de `POST /extraccion/exportaciones` (dec4 H1.S2.M1, plan 2026-10-24 H4.S1.M5).
 * El servicio `extraccion` no existe: el contrato se ejercita contra el doble de HttpTestingController en
 * los tres niveles (aceptado | limite | invalido). No es la verificación contra el servidor real.
 */
describe('Exportador (doble del contrato de exportaciones)', () => {
  const GW = 'https://api.test'
  const pedido: PedidoDeExportacion = { recurso: 'bitacora', formato: 'csv', filtros: { entidad: 'cupo' } }
  let exportador: Exportador
  let http: HttpTestingController
  let sesion: Sesion

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    exportador = TestBed.inject(Exportador)
    http = TestBed.inject(HttpTestingController)
    sesion = TestBed.inject(Sesion)
  })

  afterEach(() => http.verify())

  it('aceptado: envía el pedido tal cual al gateway y devuelve la exportación con su huella de vencimiento y tope', () => {
    const respuesta: ExportacionSolicitada = { id: 'e1', estado: 'pendiente', caducaIso: '2026-12-10T00:00:00Z', topeDeDescargasRestante: 3 }
    let recibida: ExportacionSolicitada | undefined
    exportador.solicitar(pedido).subscribe((r) => (recibida = r))

    const req = http.expectOne(`${GW}/extraccion/exportaciones`)
    expect(req.request.method).toBe('POST')
    expect(req.request.body).toEqual(pedido)
    req.flush(respuesta)

    expect(recibida).toEqual(respuesta)
  })

  it('límite: una exportación ya vencida o sin descargas se entrega sin maquillar; el permiso se pide por recurso', () => {
    const agotada: ExportacionSolicitada = { id: 'e2', estado: 'vencida', caducaIso: '2026-12-09T00:00:00Z', topeDeDescargasRestante: 0 }
    let recibida: ExportacionSolicitada | undefined
    exportador.solicitar({ ...pedido, filtros: {} }).subscribe((r) => (recibida = r))
    http.expectOne(`${GW}/extraccion/exportaciones`).flush(agotada)
    expect(recibida?.estado).toBe('vencida')
    expect(recibida?.topeDeDescargasRestante).toBe(0)

    expect(exportador.permisoRequerido('bitacora')).toBe('exportar:bitacora')
    expect(exportador.puedeExportar('bitacora')).toBe(false)
    sesion.abrir('token-de-prueba', ['exportar:bitacora'], 'OPERADOR', 'sujeto-sintetico')
    expect(exportador.puedeExportar('bitacora')).toBe(true)
    expect(exportador.puedeExportar('usuarios')).toBe(false)
  })

  it('inválido: el rechazo de negocio (422 tope de descargas), el 500 y la caída de red llegan a quien llama como error, sin inventar éxito', () => {
    const errores: HttpErrorResponse[] = []
    const pedir = () => exportador.solicitar(pedido).subscribe({ next: () => errores.push(new HttpErrorResponse({ status: 200 })), error: (e) => errores.push(e) })

    pedir()
    http.expectOne(`${GW}/extraccion/exportaciones`).flush({ codigo: 'AP-CU58-06' }, { status: 422, statusText: 'Unprocessable Entity' })
    pedir()
    http.expectOne(`${GW}/extraccion/exportaciones`).flush('boom', { status: 500, statusText: 'Server Error' })
    pedir()
    http.expectOne(`${GW}/extraccion/exportaciones`).error(new ProgressEvent('error'), { status: 0 })

    expect(errores.map((e) => e.status)).toEqual([422, 500, 0])
  })
})
