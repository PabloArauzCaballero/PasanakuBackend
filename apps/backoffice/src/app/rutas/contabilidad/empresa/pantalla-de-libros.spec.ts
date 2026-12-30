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
    await responder(f, http, '/erp/libros/COMPRAS', { renglones: [renglon()], truncado: false, ventasSinFecha: 0 })
    expect(textoDe(f)).toContain('BOB 1240.50')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · un mes sin documentos lo dice; con error ofrece reintentar', async () => {
    const f = await montarConsulta(PantallaDeLibros)
    await responder(f, http, '/erp/libros/COMPRAS', { renglones: [], truncado: false, ventasSinFecha: 0 })
    expect(textoDe(f)).toContain('No hay documentos en ese mes.')
    ;(f.componentInstance as unknown as { pedir(): void }).pedir()
    await responder(f, http, '/erp/libros/COMPRAS', {}, 500)
    expect(textoDe(f)).toContain('Volver a intentar')
  })

  it('límite · avisa las ventas sin fecha aunque el mes tenga renglones, con la nota de crédito en negativo', async () => {
    const f = await montarConsulta(PantallaDeLibros)
    const nota = renglon({ documentoId: 'd-2', clase: 'NOTA_DE_CREDITO', importe: { monto: '-40.00', moneda: 'BOB' } })
    await responder(f, http, '/erp/libros/COMPRAS', { renglones: [nota], truncado: false, ventasSinFecha: 3 })
    expect(textoDe(f)).toContain('Faltan 3 venta(s)')
    expect(textoDe(f)).toContain('-40.00')
  })

  it('límite · con documentos en dos monedas, lo exportado dice la moneda junto a cada suma', async () => {
    const f = await montarConsulta(PantallaDeLibros)
    const enDolares = renglon({ documentoId: 'd-3', importe: { monto: '10.00', moneda: 'USD' } })
    await responder(f, http, '/erp/libros/COMPRAS', { renglones: [renglon(), enDolares], truncado: false, ventasSinFecha: 0 })
    const { exportables, renglones } = f.componentInstance as unknown as { exportables: { clave: string }[]; renglones(): { suma: string; moneda: string }[] }
    expect(exportables.map((c) => c.clave).slice(-2)).toEqual(['suma', 'moneda'])
    expect(renglones().map((r) => [r.suma, r.moneda])).toEqual([['1240.50', 'BOB'], ['10.00', 'USD']])
  })
})
