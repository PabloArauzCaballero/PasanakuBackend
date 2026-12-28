import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import type { AnulacionPendiente } from '../dominio/cu210-anulaciones'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { AnularDocumento } from './anular-documento'
import { MovimientosDeDocumento } from './movimientos-de-documento'
import { TablaDeAnulaciones } from './tabla-de-anulaciones'

/** CU-210 · pedir y responder anulaciones (R-CTB-18), contra `HttpTestingController` (doble declarado, regla 65). */
const COLA = `${GW}/erp/anulaciones-pendientes?limite=10`
const PAGO = `${GW}/erp/pagos-a-proveedores/p-1/anulacion`
const pendiente = (p: Partial<AnulacionPendiente> = {}): AnulacionPendiente => ({
  anulacionId: 'a-1', documentoTipo: 'PAGO', documentoId: 'p-1', numero: 'F-0009', terceroRazonSocial: 'Proveedor Andino SRL',
  monto: { monto: '800.00', moneda: 'BOB' }, motivo: 'El banco lo rechazó', caso: 'NUNCA_SALIO', solicitadaEn: '2026-12-20T14:00:00Z', pedidaPorLaSesion: false, ...p,
})
const boton = (texto: string, dentro: ParentNode = document.body) => Array.from(dentro.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto) as HTMLButtonElement | undefined
const dialogo = () => document.querySelector('dialog[open]') as HTMLElement

async function abrirPedido(tipo: string, permiso: string) {
  const http = configurarListado([permiso])
  const f = TestBed.createComponent(AnularDocumento)
  for (const [k, v] of Object.entries({ tipo, documentoId: 'p-1', nombre: 'Pago de Bs 800,00' })) f.componentRef.setInput(k, v)
  let pedida = 0
  f.componentInstance.pedida.subscribe(() => pedida++)
  document.body.append(f.nativeElement)
  await esperar(f)
  return { http, f, pedidas: () => pedida }
}

describe('AnularDocumento · pedir', () => {
  it('límite · un pago sin caso ni motivo no se envía, y cada error está en su campo', async () => {
    const { http, f } = await abrirPedido('PAGO', 'CONTABILIDAD_ERP_PAGAR')
    boton('Pedir anulación')!.click()
    await esperar(f)
    boton('Pedir anulación', dialogo())!.click()
    await esperar(f)
    http.expectNone(PAGO)
    expect(textoDe(f)).toContain('Elegí qué pasó con el dinero')
    expect(textoDe(f)).toContain('Escribí por qué se anula')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('aceptado · si el dinero volvió pide el número, lo envía y avisa a quien lo aloja', async () => {
    const { http, f, pedidas } = await abrirPedido('PAGO', 'CONTABILIDAD_ERP_PAGAR')
    boton('Pedir anulación')!.click()
    await esperar(f)
    const radio = dialogo().querySelector('input[value=DINERO_VOLVIO]') as HTMLInputElement
    radio.click()
    await esperar(f)
    const area = dialogo().querySelector('textarea')!
    area.value = ' Lo devolvió el banco '
    area.dispatchEvent(new Event('input'))
    boton('Pedir anulación', dialogo())!.click()
    await esperar(f)
    expect(textoDe(f)).toContain('Escribí el número de la devolución')
    const numero = dialogo().querySelector('input:not([type=radio])') as HTMLInputElement
    numero.value = 'DEV-1'
    numero.dispatchEvent(new Event('input'))
    await esperar(f)
    boton('Pedir anulación', dialogo())!.click()
    const pedido = http.expectOne(PAGO)
    expect(pedido.request.body).toEqual({ motivo: 'Lo devolvió el banco', caso: 'DINERO_VOLVIO', numeroDevolucion: 'DEV-1' })
    pedido.flush({ codigo: 'AP-CU210-02', mensaje: 'interno', trazaId: 't' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(textoDe(f)).toContain('ya tiene una anulación')
    expect(dialogo().querySelector('textarea')!.value).toContain('Lo devolvió el banco')
    boton('Pedir anulación', dialogo())!.click()
    http.expectOne(PAGO).flush({ anulacionId: 'a-1' }, { status: 201, statusText: 'x' })
    await esperar(f)
    expect(pedidas()).toBe(1)
  })

  it('límite · corregir un dato equivocado lo pide otra persona; quien registró el pago deja dicho que no hay otra', async () => {
    const http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const url = `${GW}/erp/facturas-de-proveedor/f-1/pagos`
    const pago = { monto: { monto: '10.00', moneda: 'BOB' }, formaPago: 'TRANSFERENCIA', numeroComprobante: 'T-1', fechaPago: '2026-12-20T14:00:00Z', estado: 'VIGENTE' }
    const f = await montarListado(http, MovimientosDeDocumento, url, { cuerpo: { items: [{ ...pago, pagoId: 'p-1', registradoPorLaSesion: true }] } }, { tipo: 'PAGO', documentoId: 'f-1', titulo: 'Pagos' })
    boton('Pedir anulación')!.click()
    await esperar(f)
    ;(document.querySelector('input[value=DATO_EQUIVOCADO]') as HTMLInputElement).click()
    const area = document.querySelector('ap-dialogo textarea') as HTMLTextAreaElement
    area.value = 'Importe mal copiado'
    area.dispatchEvent(new Event('input'))
    await esperar(f)
    const enviar = () => Array.from(document.querySelectorAll('button')).filter((b) => b.textContent?.trim() === 'Pedir anulación').at(-1)!.click()
    enviar()
    await esperar(f)
    http.expectNone(PAGO)
    expect(textoDe(f)).toContain('Lo pide otra persona')
    ;(document.querySelector('ap-dialogo input[type=checkbox]') as HTMLInputElement).click()
    await esperar(f)
    enviar()
    const pedido = http.expectOne(PAGO)
    expect(pedido.request.body).toEqual({ motivo: 'Importe mal copiado', caso: 'DATO_EQUIVOCADO', sinOtraPersona: true })
    pedido.flush({ anulacionId: 'a-1' }, { status: 201, statusText: 'x' })
    await esperar(f)
    http.expectOne(url).flush({ items: [{ ...pago, pagoId: 'p-2', reemplazaA: 'p-1' }, { ...pago, pagoId: 'p-1', estado: 'ANULADO' }] })
    await esperar(f)
    expect(textoDe(f)).toContain('Corrige al pago anulado')
  })

  it('sin el permiso de ese documento no se ofrece', async () => {
    const { f } = await abrirPedido('PAGO', 'CONTABILIDAD_ERP_COBRAR')
    expect(boton('Pedir anulación', f.nativeElement)).toBeUndefined()
  })
})

describe('TablaDeAnulaciones · responder', () => {
  it('aceptado · otra persona confirma: dice cuánto deja de contar, lo envía y recarga', async () => {
    const http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeAnulaciones, COLA, { cuerpo: { items: [pendiente()], hayMas: false } })
    expect(textoDe(f)).toContain('Nunca salió del banco')
    boton('Confirmar', f.nativeElement)!.click()
    await esperar(f)
    expect(textoDe(f)).toContain('Deja de contar por Bs 800,00')
    boton('Confirmar la anulación')!.click()
    await esperar(f)
    const pedido = http.expectOne(`${PAGO}/resolucion`)
    expect(pedido.request.body).toEqual({ resultado: 'CONFIRMADA' })
    pedido.flush(null, { status: 204, statusText: 'x' })
    await esperar(f)
    http.expectOne(COLA).flush({ items: [], hayMas: false })
    await esperar(f)
    expect(textoDe(f)).toContain('Anulación confirmada: Pago de la factura F-0009')
    expect(textoDe(f)).toContain('No hay anulaciones por confirmar')
  })

  it('límite · quien la pidió la puede retirar, no confirmar', async () => {
    const http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeAnulaciones, COLA, { cuerpo: { items: [pendiente({ pedidaPorLaSesion: true })], hayMas: false } })
    expect(boton('Confirmar', f.nativeElement)).toBeUndefined()
    expect(boton('Retirar', f.nativeElement)).toBeDefined()
    expect(textoDe(f)).toContain('la confirma otra persona')
  })

  it('límite · con el permiso de otro documento se ve, pero no se responde', async () => {
    const http = configurarListado(['CONTABILIDAD_ERP_COBRAR'])
    const f = await montarListado(http, TablaDeAnulaciones, COLA, { cuerpo: { items: [pendiente()], hayMas: false } })
    expect(boton('Confirmar', f.nativeElement)).toBeUndefined()
    expect(textoDe(f)).toContain('La responde quien opera ese documento')
  })

  it('error · el rechazo del servidor se dice con sus palabras y la cola se vuelve a leer', async () => {
    const http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const f = await montarListado(http, TablaDeAnulaciones, COLA, { cuerpo: { items: [pendiente()], hayMas: false } })
    boton('Confirmar', f.nativeElement)!.click()
    await esperar(f)
    boton('Confirmar la anulación')!.click()
    await esperar(f)
    http.expectOne(`${PAGO}/resolucion`).flush({ codigo: 'AP-CU210-04', mensaje: 'interno', trazaId: 't' }, { status: 422, statusText: 'x' })
    await esperar(f)
    http.expectOne((r) => r.url.includes('anulaciones-pendientes')).flush({ items: [], hayMas: false })
    await esperar(f)
    expect(textoDe(f)).toContain('La tiene que confirmar otra persona')
    expect(textoDe(f)).not.toContain('Proveedor Andino SRL')
  })
})

describe('MovimientosDeDocumento', () => {
  it('el anulado se ve y no se vuelve a anular; el vigente, sí', async () => {
    const http = configurarListado(['CONTABILIDAD_ERP_PAGAR'])
    const pago = { monto: { monto: '10.00', moneda: 'BOB' }, formaPago: 'TRANSFERENCIA', numeroComprobante: 'T-1', fechaPago: '2026-12-20T14:00:00Z' }
    const f = await montarListado(http, MovimientosDeDocumento, `${GW}/erp/facturas-de-proveedor/f-1/pagos`, { cuerpo: { items: [{ ...pago, pagoId: 'p-1', estado: 'VIGENTE' }, { ...pago, pagoId: 'p-2', estado: 'ANULADO' }] } }, { tipo: 'PAGO', documentoId: 'f-1', titulo: 'Pagos de la factura F-1' })
    expect(textoDe(f)).toContain('Anulado')
    expect(f.nativeElement.querySelectorAll('[apAccionDeFila]')).toHaveLength(1)
  })

  it('aceptado · el cobro que se devolvió se pide anular con su número, por su propia ruta, y la lista se vuelve a leer', async () => {
    const http = configurarListado(['CONTABILIDAD_ERP_COBRAR'])
    const url = `${GW}/erp/cuentas-por-cobrar/c-1/cobros`
    const cobro = { cobroId: 'k-1', monto: { monto: '10.00', moneda: 'BOB' }, formaCobro: 'QR', fechaCobro: '2026-12-20T14:00:00Z', estado: 'VIGENTE' }
    const f = await montarListado(http, MovimientosDeDocumento, url, { cuerpo: { items: [cobro] } }, { tipo: 'COBRO', documentoId: 'c-1', titulo: 'Cobros' })
    expect(textoDe(f)).toContain('Sin asentar')
    expect(textoDe(f)).not.toContain('sin número')
    boton('Pedir anulación')!.click()
    await esperar(f)
    expect(textoDe(f)).toContain('Nunca entró al banco')
    ;(document.querySelector('input[value=DINERO_VOLVIO]') as HTMLInputElement).click()
    await esperar(f)
    for (const [selector, valor] of [['ap-dialogo textarea', 'Pagó dos veces'], ['ap-dialogo input:not([type=radio])', 'DEV-7']] as const) {
      const c = document.querySelector(selector) as HTMLInputElement
      c.value = valor
      c.dispatchEvent(new Event('input'))
    }
    await esperar(f)
    Array.from(document.querySelectorAll('button')).filter((b) => b.textContent?.trim() === 'Pedir anulación').at(-1)!.click()
    const pedido = http.expectOne(`${GW}/erp/cobros/k-1/anulacion`)
    expect(pedido.request.body).toEqual({ motivo: 'Pagó dos veces', caso: 'DINERO_VOLVIO', numeroDevolucion: 'DEV-7' })
    pedido.flush({ anulacionId: 'a-1' }, { status: 201, statusText: 'x' })
    await esperar(f)
    http.expectOne(url).flush({ items: [{ ...cobro, estado: 'ANULADO', anulacionSinAsentar: true }] })
    await esperar(f)
    expect(textoDe(f)).toContain('Anulado')
    expect(boton('Pedir anulación')).toBeUndefined()
  })
})
