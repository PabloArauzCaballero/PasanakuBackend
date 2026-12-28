import { Router } from '@angular/router'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it, vi } from 'vitest'
import { abrir, asiento, boton, enlaces, id, LECTOR, LIBRO } from '../listado/libro.apoyo'

describe('Libro de asientos · [UI contra HTTP simulado] CU-192', () => {
  const pagina = (items: unknown[], proximo: number | null = null) => ({ items, proximoAntesDeNumero: proximo })

  it('los filtros de la dirección viajan al servidor; la fila lleva a su asiento', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/asientos?desde=2026-12-01&hasta=2026-12-10&operacion=RECARGA&moneda=BOB&situacion=VIGENTE&cuentaCodigo=1.1.01')
    const p = http.expectOne((r) => r.url === `${LIBRO}/asientos`)
    expect(Object.fromEntries(p.request.params.keys().map((k) => [k, p.request.params.get(k)]))).toEqual({
      desde: '2026-12-01', hasta: '2026-12-10', cuentaCodigo: '1.1.01', moneda: 'BOB', situacion: 'VIGENTE', tipoDeMovimiento: 'RECARGA', limite: '25',
    })
    p.flush(pagina([asiento(7)]))
    await asentar()
    expect(enlaces(el())).toContain(`/contabilidad/asientos/${id(7)}`)
    expect(el().textContent).toContain('Recarga de saldo')
  })

  it('una entrega se busca por el origen, porque no mueve billetera; lo inválido de la dirección se ignora', async () => {
    const { http } = await abrir('/contabilidad/asientos?operacion=ENTREGA&desde=2026-02-31&moneda=EUR&situacion=toString&otro=1')
    const p = http.expectOne((r) => r.url === `${LIBRO}/asientos`)
    expect(p.request.params.keys().sort()).toEqual(['limite', 'origenTipo'])
    expect(p.request.params.get('origenTipo')).toBe('ENTREGA')
  })

  it('«Siguiente» pide desde el último número', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/asientos')
    http.expectOne((r) => r.url === `${LIBRO}/asientos`).flush(pagina([asiento(9), asiento(8)], 8))
    await asentar()
    boton(el(), 'Siguiente')!.click()
    expect(http.expectOne((r) => r.url === `${LIBRO}/asientos`).request.params.get('antesDeNumero')).toBe('8')
  })

  it('un asiento roto se marca y no muestra un total que no existe', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/asientos')
    const roto = asiento(5, { cuadra: false, moneda: null, totalDebe: null, totalHaber: null, totales: [{ moneda: 'BOB', debe: '5.00', haber: '0.00' }, { moneda: 'USD', debe: '0.00', haber: '5.00' }] })
    http.expectOne((r) => r.url === `${LIBRO}/asientos`).flush(pagina([roto, asiento(4, { cuadra: false, moneda: null, totales: [], lineas: [] })]))
    await asentar()
    expect(el().textContent).toContain('No cuadra')
    expect(el().textContent).toContain('Varias monedas')
    expect(el().textContent).toContain('Sin líneas')
  })

  it('distingue «no hay asientos» de «el filtro no trajo nada», y quitar los filtros limpia la dirección', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/asientos?moneda=USD')
    http.expectOne((r) => r.url === `${LIBRO}/asientos`).flush(pagina([]))
    await asentar()
    expect(el().textContent).toContain('Ningún asiento coincide')
    boton(el(), 'Quitar filtros')!.click()
    await asentar()
    expect(TestBed.inject(Router).url).toBe('/contabilidad/asientos')
    http.expectOne((r) => r.url === `${LIBRO}/asientos`).flush(pagina([]))
    await asentar()
    expect(el().textContent).toContain('Todavía no hay asientos en el libro')
  })

  it('403 ⇒ sin acceso; 500 ⇒ error propio con código de seguimiento y reintento', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/asientos')
    http.expectOne((r) => r.url === `${LIBRO}/asientos`).flush({ codigo: 'X', mensaje: 'crudo', trazaId: 'tz-1' }, { status: 500, statusText: 'x' })
    await asentar()
    expect(el().textContent).toContain('tz-1')
    expect(el().textContent).not.toContain('crudo')
    boton(el(), 'Volver a intentar')!.click()
    http.expectOne((r) => r.url === `${LIBRO}/asientos`).flush({}, { status: 403, statusText: 'x' })
    await asentar()
    expect(el().textContent).toContain('No tenés acceso a esto.')
  })

  it('sin permiso de lectura la ruta no monta y no pide nada', async () => {
    const { http } = await abrir('/contabilidad/asientos', ['CONTABILIDAD_ERP_COBRAR'])
    expect(TestBed.inject(Router).url).toBe('/tablero')
    http.expectNone(() => true)
  })

  it('CU-193 · exporta con los mismos filtros; sin el permiso el botón no está; el tope se explica', async () => {
    const lector = await abrir('/contabilidad/asientos')
    expect(boton(lector.el(), 'Exportar')).toBeUndefined()
    TestBed.resetTestingModule()

    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:x', revokeObjectURL: () => undefined }))
    const { http, el, asentar } = await abrir('/contabilidad/asientos?moneda=USD', [...LECTOR, 'CONTABILIDAD_ERP_REPORTES'])
    http.expectOne((r) => r.url === `${LIBRO}/asientos`).flush(pagina([]))
    await asentar()
    boton(el(), 'Exportar')!.click()
    const p = http.expectOne((r) => r.url === `${LIBRO}/asientos/exportacion`)
    expect(p.request.params.get('moneda')).toBe('USD')
    p.flush(new Blob(['x']), { headers: { 'X-Hash-Contenido': 'abcdef1234' } })
    await asentar()
    expect(el().textContent).toContain('Archivo descargado')
    expect(el().textContent).toContain('abcdef1234')
    boton(el(), 'Exportar')!.click()
    http.expectOne((r) => r.url === `${LIBRO}/asientos/exportacion`).flush(new Blob(['{}']), { status: 422, statusText: 'x' })
    await asentar()
    expect(el().textContent).toContain('pasa los 5000 asientos')
    vi.unstubAllGlobals()
  })

  it('CU-193 · sumas y saldos y mayor piden las fechas filtradas; sin fechas o sin cuenta no se puede', async () => {
    const sinFechas = await abrir('/contabilidad/asientos', [...LECTOR, 'CONTABILIDAD_ERP_REPORTES'])
    expect(boton(sinFechas.el(), 'Sumas y saldos')!.disabled).toBe(true)
    expect(sinFechas.el().textContent).toContain('filtrá con «Desde» y «Hasta»')
    TestBed.resetTestingModule()

    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:x', revokeObjectURL: () => undefined }))
    const { http, el, asentar } = await abrir('/contabilidad/asientos?desde=2026-12-01&hasta=2026-12-10&cuentaCodigo=1.1.01', [...LECTOR, 'CONTABILIDAD_ERP_REPORTES'])
    http.expectOne((r) => r.url === `${LIBRO}/asientos`).flush(pagina([]))
    await asentar()
    for (const [texto, ruta, claves] of [
      ['Sumas y saldos', 'sumas-y-saldos', ['desde', 'hasta']],
      ['Mayor de la cuenta', 'mayor', ['cuentaCodigo', 'desde', 'hasta']],
    ] as const) {
      boton(el(), texto)!.click()
      const p = http.expectOne((r) => r.url === `${LIBRO}/reportes/${ruta}`)
      expect(p.request.params.keys().sort()).toEqual([...claves])
      p.flush(new Blob(['x']), { headers: { 'X-Hash-Contenido': 'abcdef1234' } })
      await asentar()
      expect(el().textContent).toContain('Archivo descargado')
    }
    vi.unstubAllGlobals()
  })
})
