import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { configurarListado, textoDe } from '../listado/listado.apoyo'
import { montarConsulta, responder } from './consulta.apoyo'
import { PantallaDeCruce } from './pantalla-de-cruce'

const extracto = { extractoId: 'e-1', moneda: 'BOB', desde: '2026-12-01', hasta: '2026-12-10', lineas: 1, cargadoEn: '2026-12-11T10:00:00Z' }
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const botonDe = (el: HTMLElement, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes(texto)) as HTMLButtonElement

describe('PantallaDeCruce', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurarListado(['CONTABILIDAD_ERP_REPORTES'])))

  it('aceptado · muestra la propuesta y los saldos del libro; quien solo lee no carga', async () => {
    const f = await montarConsulta(PantallaDeCruce)
    await responder(f, http, '/erp/banco/extractos', { items: [extracto] })
    botonDe(f.nativeElement, '2026-12-01').click()
    await responder(f, http, '/erp/banco/extractos/e-1/cruce', {
      saldoInicialSegunMayor: bob('1000.00'), saldoFinalSegunMayor: bob('900.00'), movimientosSinLinea: [],
      lineas: [{ orden: 1, fecha: '2026-12-10', descripcion: 'Alquiler', sentido: 'EGRESO', importe: bob('100.00'), situacion: 'NINGUNA', propuestas: [] }],
    })
    expect(textoDe(f)).toContain('BOB 900.00')
    expect(textoDe(f)).toContain('Sin coincidencia')
    expect(f.nativeElement.querySelector('input[type=file]')).toBeNull()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite e inválido · sin extractos lo dice; si el libro no responde, ofrece reintentar', async () => {
    const f = await montarConsulta(PantallaDeCruce)
    await responder(f, http, '/erp/banco/extractos', { items: [] })
    expect(textoDe(f)).toContain('Todavía no se cargó ningún extracto.')
    ;(f.componentInstance as unknown as { ver(id: string): void }).ver('e-1')
    await responder(f, http, '/erp/banco/extractos/e-1/cruce', {}, 503)
    expect(textoDe(f)).toContain('Volver a intentar')
  })
})
