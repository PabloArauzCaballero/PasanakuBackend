import type { HttpTestingController } from '@angular/common/http/testing'
import type { Type } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import type { OrdenDeCompra } from '../dominio/cu102-compras'
import { configurarListado, esperar } from '../listado/listado.apoyo'

/** Lo que comparten las pruebas de las altas de Compras. */
export const COMPRAS = ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR']
export const orden = (p: Partial<OrdenDeCompra> = {}): OrdenDeCompra => ({
  ordenCompraId: 'o-1', numero: 'OC-1', terceroComercialId: 't-1', terceroRazonSocial: 'Imprenta Sur', centroCostoId: 'c-1', centroCostoNombre: 'Operaciones', estado: 'APROBADA',
  monto: { monto: '300.00', moneda: 'BOB' }, creadaEn: '2026-12-20T14:00:00Z', porFacturar: { monto: '180.00', moneda: 'BOB' }, creadaPorLaSesion: false, ...p,
})

export async function abrir<T>(componente: Type<T>, entradas: Record<string, unknown> = {}): Promise<{ http: HttpTestingController; f: ComponentFixture<T> }> {
  const http = configurarListado(COMPRAS)
  const f = TestBed.createComponent(componente)
  for (const [k, v] of Object.entries(entradas)) f.componentRef.setInput(k, v)
  document.body.append(f.nativeElement)
  await esperar(f)
  return { http, f }
}
export const control = (f: ComponentFixture<unknown>, etiqueta: string) => {
  const l = Array.from((f.nativeElement as HTMLElement).querySelectorAll('label')).find((x) => x.textContent?.trim() === etiqueta)!
  return document.getElementById(l.htmlFor) as HTMLInputElement
}
export const escribir = (f: ComponentFixture<unknown>, etiqueta: string, valor: string) => {
  const c = control(f, etiqueta)
  c.value = valor
  c.dispatchEvent(new Event(c.tagName === 'SELECT' ? 'change' : 'input'))
}
export async function enviar(f: ComponentFixture<unknown>, texto: string): Promise<void> {
  await esperar(f)
  Array.from((f.nativeElement as HTMLElement).querySelectorAll('button')).find((b) => b.textContent?.trim() === texto)!.click()
  await esperar(f)
}
export const errorDe = (f: ComponentFixture<unknown>, etiqueta: string) => document.getElementById(control(f, etiqueta).getAttribute('aria-describedby') ?? '')?.textContent?.trim()
export const llenarFactura = (f: ComponentFixture<unknown>, monto: string, vence = '2027-01-20') => {
  escribir(f, 'Número de la factura', 'F-7')
  escribir(f, 'Fecha de emisión', '2026-12-20')
  escribir(f, 'Fecha de vencimiento', vence)
  escribir(f, 'Monto de la factura', monto)
}
