import { By } from '@angular/platform-browser'
import { HttpTestingController } from '@angular/common/http/testing'
import { describe, expect, it } from 'vitest'
import type { FacturaDeProveedor } from '../dominio/cu103-facturas'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { FichaDeFactura } from './ficha-de-factura'
import { TablaDeFacturas } from './tabla-de-facturas'

/** H5.S1.M3 · CU-103 sobre el listado por cursor. Mismo doble y mismos datos sintéticos que `tablas-de-compras.spec.ts`. */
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

describe('TablaDeFacturas · CU-103 por cursor', () => {
  let http: HttpTestingController

  it('límite · una factura anulada no es «Vencida» ni «Al día»: no sale con ninguno de los dos filtros', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const items = [factura({ numeroFactura: 'F-VENCIDA', fechaVencimiento: '2020-01-01' }), factura({ facturaProveedorId: 'f-2', numeroFactura: 'F-ALDIA' }), factura({ facturaProveedorId: 'f-3', numeroFactura: 'F-ANULADA', estado: 'ANULADA' })]
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items } })
    expect(textoDe(f)).toContain('F-ANULADA')
    const elegir = async (texto: string) => {
      const opcion = Array.from((f.nativeElement as HTMLElement).querySelectorAll('option')).find((o) => o.textContent?.trim() === texto)!
      const selector = opcion.closest('select')!
      selector.value = opcion.value
      selector.dispatchEvent(new Event('change'))
      await esperar(f)
      return ['F-VENCIDA', 'F-ALDIA', 'F-ANULADA'].filter((n) => textoDe(f).includes(n))
    }
    expect(await elegir('Vencida con saldo')).toEqual(['F-VENCIDA'])
    expect(await elegir('Al día')).toEqual(['F-ALDIA'])
  })

  it('límite · un gasto que no se sumó a ningún presupuesto se dice en su fila, y sólo en esa', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura({ sinAsignar: true }), factura({ facturaProveedorId: 'f-2', numeroFactura: 'F-0010' })] } })
    const filas = [...f.nativeElement.querySelectorAll('tbody tr')].map((r) => (r as HTMLElement).textContent ?? '')
    expect(filas.map((x) => x.includes('Gasto sin asignar'))).toEqual([true, false])
  })

  it('límite · dice «Sin asentar» en la aprobada que el libro no asentó, no en la asentada ni en la que espera aprobación', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const items = [
      factura({ estado: 'APROBADA', asientoContableId: null }),
      factura({ facturaProveedorId: 'f-2', numeroFactura: 'F-0010', estado: 'APROBADA', asientoContableId: 'a-1' }),
      factura({ facturaProveedorId: 'f-3', numeroFactura: 'F-0011', estado: 'REGISTRADA', asientoContableId: null }),
      factura({ facturaProveedorId: 'f-4', numeroFactura: 'F-0012', estado: 'ANULADA', asientoContableId: 'a-2', anulacionSinAsentar: true }),
      factura({ facturaProveedorId: 'f-5', numeroFactura: 'F-0013', estado: 'ANULADA', asientoContableId: 'a-3' }),
    ]
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items } })
    const filas = [...f.nativeElement.querySelectorAll('tbody tr')].map((r) => (r as HTMLElement).textContent ?? '')
    expect(filas.map((x) => /Anulación sin asentar|Sin asentar/.exec(x)?.[0] ?? '')).toEqual(['Sin asentar', '', '', 'Anulación sin asentar', ''])
  })

  it('aceptado · con CONTABILIDAD_ERP_PAGAR y sin haberla aprobado, ofrece pagar como acción de fila con ícono', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura()] } })
    const pagar = botonDe(f.nativeElement, 'Registrar el pago')!
    expect(pagar.querySelector('ap-icono')).not.toBeNull()
    expect(pagar.getAttribute('aria-label')).toBe('Registrar el pago de la factura F-0009')
  })

  it('aceptado · el pago confirmado por el servidor recarga la lista y lo dice', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura()] } })
    botonDe(f.nativeElement, 'Registrar el pago')!.click()
    await esperar(f)
    f.debugElement.query(By.directive(FichaDeFactura)).componentInstance.pagada.emit()
    await esperar(f)
    http.expectOne(FACTURAS).flush({ items: [factura({ estado: 'PAGADA', saldoPendiente: { monto: '0.00', moneda: 'BOB' } })] })
    await esperar(f)
    await esperar(f)
    expect(textoDe(f)).toContain('El pago de la factura F-0009 quedó registrado')
    expect(botonDe(f.nativeElement.querySelector('tbody'), 'Registrar el pago')).toBeUndefined()
  })

  it('límite · aprobadaPorLaSesion (lo resuelve el servidor): no ofrece pagar, dice por qué (R-CTB-05)', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura({ aprobadaPorLaSesion: true })] } })
    expect(botonDe(f.nativeElement, 'Registrar el pago')).toBeUndefined()
    expect(textoDe(f)).toContain('no puede autorizar su pago')
  })

  it('correcto · el vencimiento es un día sin hora: se muestra el día que es, no el anterior', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura({ fechaVencimiento: '2099-10-02' })] } })
    expect(textoDe(f)).toContain('2 oct 2099')
    expect(textoDe(f)).not.toContain('1 oct 2099')
  })

  it('límite · una factura vencida con saldo se marca y el filtro «Vencida con saldo» la aísla en la página', async () => {
    http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [factura(), factura({ facturaProveedorId: 'f-2', numeroFactura: 'F-0010', fechaVencimiento: '2020-01-01' })] } })
    const chips = Array.from(f.nativeElement.querySelectorAll('tbody ap-chip-estado') as NodeListOf<HTMLElement>).map((c) => c.textContent?.trim())
    expect(chips.filter((c) => c === 'Vencida')).toHaveLength(1)
    ;(f.componentInstance as unknown as { listado: { filtrar(n: string, v: string): void } }).listado.filtrar('vencimiento', 'VENCIDA')
    await esperar(f)
    expect(f.nativeElement.querySelectorAll('tbody tr')).toHaveLength(1)
    expect(textoDe(f)).toContain('F-0010')
  })

  it('error · 403: alerta traducida, sin cuerpo del backend', async () => {
    http = configurarListado([])
    const f = await montarListado(http, TablaDeFacturas, FACTURAS, { status: 403, cuerpo: { mensaje: 'interno', trazaId: 'tz-403' } })
    expect(f.nativeElement.querySelector('ap-estado-de-error[role="alert"]')?.textContent).toContain('No tenés acceso a esto.')
    expect(textoDe(f)).not.toContain('interno')
  })
})
