import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { CABECERA_DE_HASH } from '../dominio/cu106-estados-financieros'
import { configurarListado, montarListado, textoDe } from '../listado/listado.apoyo'
import { PantallaDeEstadosGenerados } from './pantalla-de-estados-generados'

const LISTA = 'http://gw/api/v1/erp/estados-financieros?limite=10'
const botonDe = (el: HTMLElement, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes(texto)) as HTMLButtonElement | undefined
const estado = (extra: object = {}) => ({ estadoFinancieroId: 'ef-1', tipo: 'BALANCE_GENERAL', anio: 2026, mes: 11, generadoEn: '2026-12-02T14:00:00Z', hashContenido: 'a1b2c3d4'.repeat(8), provisorio: false, ...extra })

describe('PantallaDeEstadosGenerados · CU-106', () => {
  let http: HttpTestingController
  const guardados: string[] = []
  beforeEach(() => {
    http = configurarListado(['CONTABILIDAD_ERP_REPORTES'])
    URL.createObjectURL = vi.fn(() => 'blob:documento')
    URL.revokeObjectURL = vi.fn()
    guardados.length = 0
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      guardados.push(this.download)
    })
  })
  afterEach(() => vi.restoreAllMocks())

  it('aceptado · dice qué documento es, de qué mes y si es provisorio; no ofrece generar', async () => {
    const f = await montarListado(http, PantallaDeEstadosGenerados, LISTA, { cuerpo: { items: [estado(), estado({ estadoFinancieroId: 'ef-2', tipo: 'ESTADO_RESULTADOS', provisorio: true })] } })
    const filas = [...f.nativeElement.querySelectorAll('tbody tr')].map((r) => (r as HTMLElement).textContent ?? '')
    expect(filas[0]).toMatch(/Balance general.*noviembre 2026.*Definitivo.*a1b2c3d4/is)
    expect(filas[1]).toMatch(/Estado de resultados.*Provisorio/is)
    expect(botonDe(f.nativeElement, 'Generar')).toBeUndefined()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('aceptado · descarga el documento y lo guarda con su hash en el nombre', async () => {
    const f = await montarListado(http, PantallaDeEstadosGenerados, LISTA, { cuerpo: { items: [estado()] } })
    botonDe(f.nativeElement.querySelector('tbody'), 'Descargar')!.click()
    http.expectOne('http://gw/api/v1/erp/estados-financieros/ef-1/documento').flush(new Blob(['{}']), { headers: { [CABECERA_DE_HASH]: estado().hashContenido } })
    f.detectChanges()
    expect(guardados).toEqual(['balance-general-noviembre-2026-definitivo-a1b2c3d4.json'])
    expect(textoDe(f)).toContain('Documento descargado')
  })

  it('rechazado · si el documento no es el sellado, no lo guarda y lo dice', async () => {
    const f = await montarListado(http, PantallaDeEstadosGenerados, LISTA, { cuerpo: { items: [estado()] } })
    botonDe(f.nativeElement.querySelector('tbody'), 'Descargar')!.click()
    http.expectOne('http://gw/api/v1/erp/estados-financieros/ef-1/documento').flush(new Blob(['otro']), { headers: { [CABECERA_DE_HASH]: 'otro' } })
    f.detectChanges()
    expect(guardados).toEqual([])
    expect(textoDe(f)).toContain('No se entrega el archivo')
  })

  it('límite · sin ninguno, dice quién los genera; con error, ofrece reintentar', async () => {
    const vacio = await montarListado(http, PantallaDeEstadosGenerados, LISTA, { cuerpo: { items: [] } })
    expect(textoDe(vacio)).toContain('Todavía no se generó ninguno')
    const caido = await montarListado(http, PantallaDeEstadosGenerados, LISTA, { cuerpo: {}, status: 500 })
    expect(botonDe(caido.nativeElement, 'Volver a intentar')).toBeDefined()
  })
})
