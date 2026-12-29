import { HttpTestingController } from '@angular/common/http/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { CLAVE_POR_CONTENIDO } from '../../../nucleo/idempotencia.interceptor'
import type { OrdenDeCompra } from '../dominio/cu102-compras'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { TablaDeOrdenes } from './tabla-de-ordenes'

/**
 * H5.S1.M2 · CU-102 sobre el listado por cursor, contra `HttpTestingController` (doble declarado
 * del gateway, regla 65). Datos sintéticos con la forma de `erp.yaml`. Tres niveles, más la acción de fila. Las facturas, en `tabla-de-facturas.spec.ts`.
 */
const ORDENES = `${GW}/erp/ordenes-de-compra?limite=10`

const orden = (p: Partial<OrdenDeCompra> = {}): OrdenDeCompra => ({
  ordenCompraId: 'o-1',
  numero: 'OC-0001',
  terceroComercialId: 't-1',
  terceroRazonSocial: 'Proveedor Andino SRL',
  centroCostoId: null,
  centroCostoNombre: null,
  estado: 'RECIBIDA_PARCIAL',
  monto: { monto: '800.00', moneda: 'BOB' },
  creadaEn: '2026-09-01T12:00:00Z',
  ...p,
})

const botonDe = (el: HTMLElement, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes(texto)) as HTMLButtonElement | undefined

describe('TablaDeOrdenes · CU-102 por cursor', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurarListado(['CONTABILIDAD_ERP_COMPRAS'])))

  it('aceptado · una orden recibida en parte se nombra y es facturable; sin centro de costo lo dice', async () => {
    const f = await montarListado(http, TablaDeOrdenes, ORDENES, { cuerpo: { items: [orden()], proximoAntesDe: null, proximoAntesDeId: null } })
    expect(textoDe(f)).toContain('Recibida en parte')
    expect(textoDe(f)).toContain('Sin centro de costo')
    expect(f.nativeElement.querySelector('.si')?.textContent).toContain('Sí')
    expect(botonDe(f.nativeElement, 'Aprobar')).toBeUndefined()
  })

  it('aceptado · «Aprobar» sobre una orden en borrador pide la confirmación, dispara el POST con clave de idempotencia y recarga', async () => {
    const f = await montarListado(http, TablaDeOrdenes, ORDENES, { cuerpo: { items: [orden({ estado: 'BORRADOR' })] } })
    expect(textoDe(f)).toContain('hay que aprobarla antes de poder facturarla')
    botonDe(f.nativeElement, 'Aprobar')!.click()
    await esperar(f)
    botonDe(document.body, 'Aprobar la orden')!.click()
    await esperar(f)
    const post = http.expectOne(`${GW}/erp/ordenes-de-compra/o-1/aprobacion`)
    expect(post.request.method).toBe('POST')
    expect(post.request.context.get(CLAVE_POR_CONTENIDO)).toBe(true)
    post.flush({ ordenCompraId: 'o-1', estado: 'APROBADA', monto: '800.00' })
    await esperar(f)
    http.expectOne(ORDENES).flush({ items: [orden({ estado: 'APROBADA' })] })
    await esperar(f)
    await esperar(f)
    expect(textoDe(f)).toContain('La orden OC-0001 quedó aprobada')
    expect(textoDe(f)).toContain('Aprobada')
  })

  it('límite · vacío', async () => {
    const f = await montarListado(http, TablaDeOrdenes, ORDENES, { cuerpo: { items: [] } })
    expect(textoDe(f)).toContain('No hay órdenes de compra con estos filtros.')
  })

  it('error · 422 AP-CU102-04 se dice con el texto del dominio', async () => {
    const f = await montarListado(http, TablaDeOrdenes, ORDENES, { status: 422, cuerpo: { codigo: 'AP-CU102-04', mensaje: 'x', trazaId: 'tz' } })
    expect(f.nativeElement.querySelector('ap-estado-de-error[role="alert"]')?.textContent).toContain('El filtro de la lista no es válido')
  })

  it('error · la aprobación rechazada se dice traducida, sin recargar, y el botón no queda trabado', async () => {
    const f = await montarListado(http, TablaDeOrdenes, ORDENES, { cuerpo: { items: [orden({ estado: 'BORRADOR' })] } })
    botonDe(f.nativeElement, 'Aprobar')!.click()
    await esperar(f)
    botonDe(document.body, 'Aprobar la orden')!.click()
    await esperar(f)
    http.expectOne(`${GW}/erp/ordenes-de-compra/o-1/aprobacion`).flush({ codigo: 'X', mensaje: 'interno', trazaId: 'tz-5' }, { status: 500, statusText: 'x' })
    await esperar(f)
    http.expectNone(ORDENES)
    expect(textoDe(f)).not.toContain('interno')
    expect(botonDe(f.nativeElement, 'Aprobar')!.disabled).toBe(false)
  })
})

describe('TablaDeOrdenes · CU-102 sin permiso de compras', () => {
  it('límite · con solo CONTABILIDAD_ERP_REPORTES, una orden en borrador no ofrece aprobar', async () => {
    const http = configurarListado(['CONTABILIDAD_ERP_REPORTES'])
    const f = await montarListado(http, TablaDeOrdenes, ORDENES, { cuerpo: { items: [orden({ estado: 'BORRADOR' })] } })
    expect(botonDe(f.nativeElement, 'Aprobar')).toBeUndefined()
  })
})
