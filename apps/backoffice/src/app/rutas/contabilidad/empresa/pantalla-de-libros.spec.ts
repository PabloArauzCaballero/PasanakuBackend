import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { configurarListado, textoDe } from '../listado/listado.apoyo'
import { montarConsulta, responder } from './consulta.apoyo'
import { PantallaDeLibros } from './pantalla-de-libros'

const renglon = (extra: object = {}) => ({ documentoId: 'd-1', clase: 'FACTURA_DE_PROVEEDOR', fecha: '2026-12-03', numero: 'F-9', contraparte: 'Proveedor de ensayo', documentoDeLaContraparte: '100200', importe: { monto: '1240.50', moneda: 'BOB' }, estado: 'VIGENTE', ...extra })

describe('PantallaDeLibros', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurarListado(['CONTABILIDAD_ERP_REPORTES'])))

  it('aceptado · pide las compras del mes y muestra el importe con su moneda', async () => {
    const f = await montarConsulta(PantallaDeLibros)
    await responder(f, http, '/erp/libros/COMPRAS', { renglones: [renglon()], truncado: false })
    expect(textoDe(f)).toContain('BOB 1240.50')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · un mes sin documentos lo dice; con error ofrece reintentar', async () => {
    const f = await montarConsulta(PantallaDeLibros)
    await responder(f, http, '/erp/libros/COMPRAS', { renglones: [], truncado: false })
    expect(textoDe(f)).toContain('No hay documentos en ese mes.')
    ;(f.componentInstance as unknown as { pedir(): void }).pedir()
    await responder(f, http, '/erp/libros/COMPRAS', {}, 500)
    expect(textoDe(f)).toContain('Volver a intentar')
  })
})
