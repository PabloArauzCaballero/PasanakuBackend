import { HttpTestingController } from '@angular/common/http/testing'
import { describe, expect, it } from 'vitest'
import type { DocumentoSinAutor } from '../dominio/cu102-autores'
import { motivoParaNoAprobar, motivoParaNoPagar, type FacturaDeProveedor } from '../dominio/cu103-facturas'
import { motivoParaNoCobrar, type CuentaPorCobrar } from '../dominio/cu104-cobros'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { TablaDeDocumentosSinAutor } from './tabla-de-documentos-sin-autor'

/** CU-102 · reconfirmar documentos de antes (R-CTB-15), contra `HttpTestingController` (doble declarado, regla 65). */
const LISTA = `${GW}/erp/documentos-sin-autor?limite=10`
const proveedor: DocumentoSinAutor = { documentoTipo: 'PROVEEDOR', documentoId: 'p-1', referencia: null, terceroRazonSocial: 'Proveedor Andino SRL' }
const boton = (el: HTMLElement, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim().includes(texto)) as HTMLButtonElement | undefined

async function abrir(permiso = 'CONTABILIDAD_ERP_COMPRAS') {
  const http: HttpTestingController = configurarListado([permiso])
  const f = await montarListado(http, TablaDeDocumentosSinAutor, LISTA, { cuerpo: { items: [proveedor], hayMas: false } })
  return { http, f }
}

async function escribirYConfirmar(f: Awaited<ReturnType<typeof abrir>>['f'], motivo: string) {
  boton(f.nativeElement, 'Reconfirmar')!.click()
  await esperar(f)
  const dialogo = document.querySelector('dialog') as HTMLElement
  const area = dialogo.querySelector('textarea')!
  area.value = motivo
  area.dispatchEvent(new Event('input'))
  await esperar(f)
  boton(dialogo, 'Reconfirmar')!.click()
  await esperar(f)
}

describe('TablaDeDocumentosSinAutor', () => {
  it('aceptado · con su motivo se reconfirma, la lista se recarga y dice qué sigue', async () => {
    const { http, f } = await abrir()
    await escribirYConfirmar(f, ' Revisé el contrato ')
    const pedido = http.expectOne(`${GW}/erp/documentos-sin-autor/PROVEEDOR/p-1/reconfirmacion`)
    expect(pedido.request.body).toEqual({ motivo: 'Revisé el contrato' })
    pedido.flush(null, { status: 204, statusText: 'x' })
    await esperar(f)
    http.expectOne(LISTA).flush({ items: [], hayMas: false })
    await esperar(f)
    expect(textoDe(f)).toContain('Proveedor Proveedor Andino SRL ya tiene responsable')
    expect(textoDe(f)).toContain('No hay documentos por reconfirmar')
  })

  it('límite · sin motivo no se envía y el campo dice qué falta', async () => {
    const { http, f } = await abrir()
    await escribirYConfirmar(f, '   ')
    http.expectNone(`${GW}/erp/documentos-sin-autor/PROVEEDOR/p-1/reconfirmacion`)
    expect(textoDe(f)).toContain('Escribí qué revisaste')
  })

  it('error · el rechazo se explica y lo escrito sigue ahí', async () => {
    const { http, f } = await abrir()
    await escribirYConfirmar(f, 'Revisé el contrato')
    http.expectOne(`${GW}/erp/documentos-sin-autor/PROVEEDOR/p-1/reconfirmacion`).flush({ codigo: 'AP-CU102-07', mensaje: 'interno', trazaId: 'tz' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(textoDe(f)).toContain('No lo podés reconfirmar')
    expect((document.querySelector('dialog textarea') as HTMLTextAreaElement).value).toBe('Revisé el contrato')
  })

  it('límite · quien solo lee ve la lista y quién lo hace, sin botón', async () => {
    const { f } = await abrir('CONTABILIDAD_ERP_REPORTES')
    expect(boton(f.nativeElement, 'Reconfirmar')).toBeUndefined()
    expect(textoDe(f)).toContain('Lo reconfirma quien carga compras o facturas')
  })

  it('una factura sin autor no ofrece aprobar ni pagar, y dice dónde se resuelve', () => {
    const factura = { estado: 'APROBADA', sinAutor: true, saldoPendiente: { monto: '10.00', moneda: 'BOB' } } as FacturaDeProveedor
    expect(motivoParaNoPagar(factura, true)).toContain('Por reconfirmar')
    expect(motivoParaNoAprobar({ ...factura, estado: 'REGISTRADA' })).toContain('Por reconfirmar')
  })

  it('con una anulación pedida, ni la factura ni la cuenta por cobrar ofrecen seguir, y dicen por qué', () => {
    const factura = { estado: 'APROBADA', anulacionPendiente: true, saldoPendiente: { monto: '10.00', moneda: 'BOB' } } as FacturaDeProveedor
    expect(motivoParaNoPagar(factura, true)).toContain('pidió anular')
    expect(motivoParaNoAprobar(factura)).toContain('pidió anular')
    const cuenta = { estado: 'PENDIENTE', anulacionPendiente: true, saldoPendiente: { monto: '10.00', moneda: 'BOB' } } as CuentaPorCobrar
    expect(motivoParaNoCobrar(cuenta, true)).toContain('pidió anular')
    expect(motivoParaNoCobrar({ ...cuenta, estado: 'ANULADA', anulacionPendiente: false }, true)).toContain('anulada')
  })

  it('si el ambiente no registra pagos ni cobros, lo dice en vez de ofrecerlos; lo pagado o anulado conserva su motivo', () => {
    const factura = { estado: 'APROBADA', pagoHabilitado: false, saldoPendiente: { monto: '10.00', moneda: 'BOB' } } as FacturaDeProveedor
    expect(motivoParaNoPagar(factura, true)).toContain('En este ambiente todavía no se registran pagos')
    expect(motivoParaNoPagar({ ...factura, cargadaPorLaSesion: true }, true)).toContain('En este ambiente')
    expect(motivoParaNoPagar({ ...factura, estado: 'ANULADA' }, true)).toContain('anulada')
    expect(motivoParaNoPagar({ ...factura, pagoHabilitado: true }, true)).toBeNull()
    const cuenta = { estado: 'PENDIENTE', cobroHabilitado: false, saldoPendiente: { monto: '10.00', moneda: 'BOB' } } as CuentaPorCobrar
    expect(motivoParaNoCobrar(cuenta, true)).toContain('En este ambiente todavía no se registran cobros')
    expect(motivoParaNoCobrar({ ...cuenta, estado: 'INCOBRABLE' }, true)).toContain('incobrable')
    expect(motivoParaNoCobrar({ ...cuenta, cobroHabilitado: true }, true)).toBeNull()
  })
})
