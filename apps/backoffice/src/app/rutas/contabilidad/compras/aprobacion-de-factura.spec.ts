import { HttpTestingController } from '@angular/common/http/testing'
import { describe, expect, it } from 'vitest'
import type { FacturaDeProveedor } from '../dominio/cu103-facturas'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { TablaDeFacturas } from './tabla-de-facturas'

/** CU-103 · aprobar una factura desde la lista (R-CTB-15), contra `HttpTestingController` (doble declarado, regla 65). */
const FACTURAS = `${GW}/erp/facturas-de-proveedor?limite=10`

const factura = (p: Partial<FacturaDeProveedor> = {}): FacturaDeProveedor => ({
  facturaProveedorId: 'f-1',
  numeroFactura: 'F-0009',
  terceroComercialId: 't-1',
  terceroRazonSocial: 'Proveedor Andino SRL',
  ordenCompraId: 'o-1',
  fechaEmision: '2026-09-02',
  fechaVencimiento: '2099-10-02',
  estado: 'APROBADA',
  monto: { monto: '800.00', moneda: 'BOB' },
  montoPagado: { monto: '0.00', moneda: 'BOB' },
  saldoPendiente: { monto: '800.00', moneda: 'BOB' },
  aprobadaPorLaSesion: false,
  asientoContableId: null,
  ...p,
})

const botonDe = (el: HTMLElement, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes(texto)) as HTMLButtonElement | undefined

describe('TablaDeFacturas · aprobar una factura', () => {
  let http: HttpTestingController

  it('aceptado · quien tiene cuentas por pagar aprueba una factura que cargó otra persona, y la lista se recarga', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura({ estado: 'REGISTRADA' })] } })
    botonDe(f.nativeElement, 'Aprobar')!.click()
    await esperar(f)
    expect(textoDe(f)).toContain('Bs 800,00 a Proveedor Andino SRL')
    // El vencimiento es el día del contrato (2099-10-02), no el anterior.
    expect(textoDe(f)).toContain('2 oct 2099')
    botonDe(document.body, 'Aprobar la factura')!.click()
    await esperar(f)
    const pedido = http.expectOne(`${GW}/erp/facturas-de-proveedor/f-1/aprobacion`)
    expect(pedido.request.body).toBeNull()
    pedido.flush({})
    await esperar(f)
    http.expectOne(FACTURAS).flush({ items: [factura()] })
    await esperar(f)
    expect(textoDe(f)).toContain('La factura F-0009 ya se puede pagar')
  })

  it.each([
    ['cargadaPorLaSesion', 'Quien cargó la factura'],
    ['pedidaPorLaSesion', 'Quien pidió la compra'],
  ])('límite · %s: no ofrece aprobar y dice por qué (R-CTB-15)', async (campo, motivo) => {
    http = configurarListado(['CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura({ estado: 'REGISTRADA', [campo]: true })] } })
    expect(botonDe(f.nativeElement, 'Aprobar')).toBeUndefined()
    expect(textoDe(f)).toContain(motivo)
  })

  it('error · el rechazo de la aprobación se dice con el texto del dominio y la factura sigue ahí', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura({ estado: 'REGISTRADA' })] } })
    botonDe(f.nativeElement, 'Aprobar')!.click()
    await esperar(f)
    botonDe(document.body, 'Aprobar la factura')!.click()
    await esperar(f)
    http.expectOne(`${GW}/erp/facturas-de-proveedor/f-1/aprobacion`).flush({ codigo: 'AP-CU103-08', mensaje: 'interno', trazaId: 'tz-8' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(textoDe(f)).toContain('la aprueba otra persona')
    expect(textoDe(f)).not.toContain('interno')
    expect(botonDe(f.nativeElement, 'Aprobar')).toBeDefined()
  })
})
