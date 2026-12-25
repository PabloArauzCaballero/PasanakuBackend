import { HttpTestingController } from '@angular/common/http/testing'
import type { Type } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import type { OrdenDeCompra } from '../dominio/cu102-compras'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { NuevaFactura } from './nueva-factura'
import { NuevaOrden } from './nueva-orden'
import { NuevoProveedor } from './nuevo-proveedor'
import { TablaDeOrdenes } from './tabla-de-ordenes'

/** CU-102 y CU-103 · las tres altas de Compras contra un doble del gateway (regla 65), en los tres niveles. */
const COMPRAS = ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR']
const orden = (p: Partial<OrdenDeCompra> = {}): OrdenDeCompra => ({
  ordenCompraId: 'o-1', numero: 'OC-1', terceroComercialId: 't-1', terceroRazonSocial: 'Imprenta Sur', centroCostoId: 'c-1', estado: 'APROBADA',
  monto: { monto: '300.00', moneda: 'BOB' }, creadaEn: '2026-12-20T14:00:00Z', porFacturar: { monto: '180.00', moneda: 'BOB' }, creadaPorLaSesion: false, ...p,
})

async function abrir<T>(componente: Type<T>, entradas: Record<string, unknown> = {}): Promise<{ http: HttpTestingController; f: ComponentFixture<T> }> {
  const http = configurarListado(COMPRAS)
  const f = TestBed.createComponent(componente)
  for (const [k, v] of Object.entries(entradas)) f.componentRef.setInput(k, v)
  document.body.append(f.nativeElement)
  await esperar(f)
  return { http, f }
}
const control = (f: ComponentFixture<unknown>, etiqueta: string) => {
  const l = Array.from((f.nativeElement as HTMLElement).querySelectorAll('label')).find((x) => x.textContent?.trim() === etiqueta)!
  return document.getElementById(l.htmlFor) as HTMLInputElement
}
const escribir = (f: ComponentFixture<unknown>, etiqueta: string, valor: string) => {
  const c = control(f, etiqueta)
  c.value = valor
  c.dispatchEvent(new Event(c.tagName === 'SELECT' ? 'change' : 'input'))
}
async function enviar(f: ComponentFixture<unknown>, texto: string): Promise<void> {
  await esperar(f)
  Array.from((f.nativeElement as HTMLElement).querySelectorAll('button')).find((b) => b.textContent?.trim() === texto)!.click()
  await esperar(f)
}
const errorDe = (f: ComponentFixture<unknown>, etiqueta: string) => document.getElementById(control(f, etiqueta).getAttribute('aria-describedby') ?? '')?.textContent?.trim()

describe('NuevoProveedor', () => {
  it('inválido · vacío no se envía: cada error está vinculado a su campo', async () => {
    const { http, f } = await abrir(NuevoProveedor)
    escribir(f, 'Correo (opcional)', 'sin-arroba')
    await enviar(f, 'Dar de alta')
    http.expectNone(`${GW}/erp/terceros`)
    expect(errorDe(f, 'Nombre o razón social')).toContain('Escribí el nombre')
    expect(errorDe(f, 'NIT o documento')).toContain('Escribí su NIT')
    expect(errorDe(f, 'Correo (opcional)')).toContain('Revisá el correo')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('aceptado · se envía una sola vez, sin espacios, y avisa recién con la respuesta', async () => {
    const { http, f } = await abrir(NuevoProveedor)
    let creado: unknown = null
    f.componentInstance.creado.subscribe((s) => (creado = s))
    escribir(f, 'Nombre o razón social', '  Imprenta Sur ')
    escribir(f, 'NIT o documento', ' 1020304 ')
    await enviar(f, 'Dar de alta')
    ;(f.componentInstance as unknown as { enviar(): void }).enviar()
    const pedido = http.expectOne(`${GW}/erp/terceros`)
    expect(pedido.request.body).toEqual({ tipo: 'PROVEEDOR', razonSocial: 'Imprenta Sur', numeroDocumento: '1020304' })
    expect(creado).toBeNull()
    pedido.flush({ terceroComercialId: 't-1', razonSocial: 'Imprenta Sur', yaExistia: false })
    expect(creado).toMatchObject({ yaExistia: false })
  })

  it('error · el rechazo del documento va en su campo, lo escrito sigue, y corregirlo lo borra', async () => {
    const { http, f } = await abrir(NuevoProveedor)
    escribir(f, 'Nombre o razón social', 'Imprenta Sur')
    escribir(f, 'NIT o documento', '1020304')
    await enviar(f, 'Dar de alta')
    http.expectOne(`${GW}/erp/terceros`).flush({ codigo: 'AP-CU102-02', mensaje: 'interno' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(errorDe(f, 'NIT o documento')).toContain('ya está registrado como cliente')
    expect(control(f, 'Nombre o razón social').value).toBe('Imprenta Sur')
    escribir(f, 'NIT o documento', '1020305')
    await esperar(f)
    expect(errorDe(f, 'NIT o documento')).not.toContain('ya está registrado')
  })

  it('error · sin servicio, el aviso va arriba y no se pierde nada', async () => {
    const { http, f } = await abrir(NuevoProveedor)
    escribir(f, 'Nombre o razón social', 'Imprenta Sur')
    escribir(f, 'NIT o documento', '1020304')
    await enviar(f, 'Dar de alta')
    http.expectOne(`${GW}/erp/terceros`).flush({}, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(textoDe(f)).toContain('no está disponible')
    expect(control(f, 'NIT o documento').value).toBe('1020304')
  })
})

describe('NuevaOrden', () => {
  const listar = (http: HttpTestingController, items: unknown[]) => http.expectOne((r) => r.url === `${GW}/erp/proveedores`).flush({ items })

  it('aceptado · se elige el proveedor por nombre y viaja su identificador', async () => {
    const { http, f } = await abrir(NuevaOrden)
    listar(http, [{ terceroId: 't-1', razonSocial: 'Imprenta Sur', documentoFinal: '304', estado: 'ACTIVO', sinAutor: false, creadoEn: '2026-12-20T14:00:00Z' }])
    await esperar(f)
    expect(control(f, 'Proveedor').textContent).toContain('Imprenta Sur · documento …304')
    escribir(f, 'Proveedor', 't-1')
    escribir(f, 'Número de la orden', 'OC-9')
    escribir(f, 'Qué se compra', 'Volantes')
    escribir(f, 'Monto total', '1.240,50')
    await enviar(f, 'Crear la orden')
    const pedido = http.expectOne(`${GW}/erp/ordenes-de-compra`)
    expect(pedido.request.body).toEqual({ terceroComercialId: 't-1', numero: 'OC-9', descripcion: 'Volantes', monto: '1240.50', moneda: 'BOB' })
    pedido.flush({ codigo: 'AP-CU102-08' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(errorDe(f, 'Número de la orden')).toContain('Ya hay una orden')
    expect(control(f, 'Monto total').value).toBe('1.240,50')
  })

  it('vacío e inválido · sin proveedores lo dice, y un monto cero no se envía', async () => {
    const { http, f } = await abrir(NuevaOrden)
    listar(http, [])
    await esperar(f)
    expect(textoDe(f)).toContain('Ningún proveedor activo coincide')
    escribir(f, 'Monto total', '0,00')
    await enviar(f, 'Crear la orden')
    http.expectNone(`${GW}/erp/ordenes-de-compra`)
    expect(errorDe(f, 'Monto total')).toContain('mayor que cero')
    expect(errorDe(f, 'Proveedor')).toContain('Elegí a quién')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('error · si no llegan los proveedores, se puede volver a pedir', async () => {
    const { http, f } = await abrir(NuevaOrden)
    http.expectOne((r) => r.url === `${GW}/erp/proveedores`).flush({}, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(textoDe(f)).toContain('No se pudieron traer los proveedores')
    await enviar(f, 'Volver a intentar')
    listar(http, [])
  })
})

describe('NuevaFactura', () => {
  const llenar = (f: ComponentFixture<unknown>, monto: string, vence = '2027-01-20') => {
    escribir(f, 'Número de la factura', 'F-7')
    escribir(f, 'Fecha de emisión', '2026-12-20')
    escribir(f, 'Fecha de vencimiento', vence)
    escribir(f, 'Monto de la factura', monto)
  }

  it('límite · lo justo que queda pasa, un centavo más no', async () => {
    const { http, f } = await abrir(NuevaFactura, { orden: orden() })
    llenar(f, '180,01')
    await enviar(f, 'Cargar la factura')
    http.expectNone(`${GW}/erp/facturas-de-proveedor`)
    expect(errorDe(f, 'Monto de la factura')).toContain('Supera lo que queda')
    escribir(f, 'Monto de la factura', '180,00')
    await enviar(f, 'Cargar la factura')
    expect(http.expectOne(`${GW}/erp/facturas-de-proveedor`).request.body).toEqual({
      terceroComercialId: 't-1', ordenCompraId: 'o-1', centroCostoId: 'c-1', numeroFactura: 'F-7', fechaEmision: '2026-12-20', fechaVencimiento: '2027-01-20', monto: '180.00', moneda: 'BOB',
    })
  })

  it('inválido · no vence antes de emitirse; repetida, lo dice en el número', async () => {
    const { http, f } = await abrir(NuevaFactura, { orden: orden() })
    llenar(f, '10,00', '2026-12-19')
    await enviar(f, 'Cargar la factura')
    expect(errorDe(f, 'Fecha de vencimiento')).toContain('antes de la emisión')
    escribir(f, 'Fecha de vencimiento', '2026-12-20')
    await enviar(f, 'Cargar la factura')
    http.expectOne(`${GW}/erp/facturas-de-proveedor`).flush({ codigo: 'AP-CU103-03' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(errorDe(f, 'Número de la factura')).toContain('ya tiene cargada')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })
})

describe('TablaDeOrdenes · qué se ofrece en cada orden', () => {
  it('la propia no se aprueba, la completa no recibe facturas, y la que tiene resto sí', async () => {
    const http = configurarListado(COMPRAS)
    const f = await montarListado(http, TablaDeOrdenes, `${GW}/erp/ordenes-de-compra?limite=10`, {
      cuerpo: { items: [orden({ ordenCompraId: 'a', numero: 'OC-A', estado: 'BORRADOR', creadaPorLaSesion: true }), orden({ ordenCompraId: 'b', numero: 'OC-B', porFacturar: { monto: '0.00', moneda: 'BOB' } }), orden()] },
    })
    const nombres = Array.from((f.nativeElement as HTMLElement).querySelectorAll('tbody button')).map((b) => b.getAttribute('aria-label'))
    expect(nombres).toContain('Cargar una factura de la orden OC-1')
    expect(nombres).not.toContain('Aprobar la orden OC-A')
    expect(nombres).not.toContain('Cargar una factura de la orden OC-B')
    expect(textoDe(f)).toContain('La creaste vos: la aprueba otra persona')
    expect(textoDe(f)).toContain('Ya se facturó todo lo aprobado')
  })
})
