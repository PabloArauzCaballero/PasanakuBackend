import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import type { FacturaDeProveedor } from '../dominio/cu103-facturas'
import type { TopeDeCompra, TopesDeCompra } from '../dominio/cu211-tope'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { escribir } from './altas.apoyo'
import { TablaDeFacturas } from './tabla-de-facturas'
import { TopeDeCompraVigente } from './tope-de-compra'

/** CU-103 y CU-211 · la segunda aprobación y su tope, contra un doble del gateway (regla 65). */
const FACTURAS = `${GW}/erp/facturas-de-proveedor?limite=10`
const TOPES = `${GW}/erp/topes-de-compra`
const GRANDE = 'CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE'
const bob = (monto: string) => ({ monto, moneda: 'BOB' as const })
const factura = (p: Partial<FacturaDeProveedor> = {}): FacturaDeProveedor => ({
  facturaProveedorId: 'f-1', numeroFactura: 'F-0009', terceroComercialId: 't-1', terceroRazonSocial: 'Proveedor Andino SRL', ordenCompraId: 'o-1', fechaEmision: '2026-09-02', fechaVencimiento: '2099-10-02',
  estado: 'REGISTRADA', monto: bob('6000.00'), montoPagado: bob('0.00'), saldoPendiente: bob('6000.00'), aprobadaPorLaSesion: false, asientoContableId: null, ...p,
})
const tope = (p: Partial<TopeDeCompra> = {}): TopeDeCompra => ({ topeId: 't-9', monto: '8000.00', vigenteDesde: '2099-01-01', estado: 'PENDIENTE', motivo: 'Más ágil', propuestoEn: '2026-12-20T14:00:00Z', propuestoPorLaSesion: false, ...p })
const boton = (texto: string) => Array.from(document.querySelectorAll('button')).filter((b) => b.textContent?.trim() === texto).at(-1) as HTMLButtonElement | undefined
const facturas = (permiso: string, f: FacturaDeProveedor) => {
  const http = configurarListado([permiso])
  return montarListado(http, TablaDeFacturas, FACTURAS, { cuerpo: { items: [f] } }).then((v) => ({ http, f: v }))
}

describe('Segunda aprobación de una compra grande', () => {
  it('aceptado · la primera persona aprueba y se dice que falta otra', async () => {
    const { http, f } = await facturas('CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', factura())
    boton('Aprobar')!.click()
    await esperar(f)
    boton('Aprobar la factura')!.click()
    http.expectOne(`${GW}/erp/facturas-de-proveedor/f-1/aprobacion`).flush({ estado: 'REGISTRADA', esperaSegundaAprobacion: true })
    await esperar(f)
    http.expectOne(FACTURAS).flush({ items: [factura({ esperaSegundaAprobacion: true, aprobadaPorLaSesion: true })] })
    await esperar(f)
    expect(textoDe(f)).toContain('falta la de otra persona')
    expect(boton('Aprobar')).toBeUndefined()
  })

  it('aceptado · quien tiene el permiso da la segunda, por su propia ruta', async () => {
    const { http, f } = await facturas(GRANDE, factura({ esperaSegundaAprobacion: true }))
    expect(textoDe(f)).toContain('Es la segunda aprobación')
    boton('Aprobar')!.click()
    await esperar(f)
    boton('Aprobar la factura')!.click()
    http.expectOne(`${GW}/erp/facturas-de-proveedor/f-1/segunda-aprobacion`).flush({ estado: 'APROBADA', esperaSegundaAprobacion: false })
    await esperar(f)
    http.expectOne(FACTURAS).flush({ items: [factura({ estado: 'APROBADA' })] })
    await esperar(f)
    expect(textoDe(f)).toContain('ya se puede pagar')
  })

  it.each([
    [GRANDE, { esperaSegundaAprobacion: true, cargadaPorLaSesion: true }, 'Quien cargó la factura'],
    [GRANDE, { esperaSegundaAprobacion: true, aprobadaPorLaSesion: true }, 'falta que la apruebe otra persona'],
    ['CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', { esperaSegundaAprobacion: true }, 'le falta la segunda aprobación'],
    ['CONTABILIDAD_ERP_PAGAR', { esperaSegundaAprobacion: true }, 'le falta la segunda aprobación'],
    [GRANDE, {}, 'todavía no está aprobada'],
  ])('límite · con %s y %o no se ofrece, y dice por qué', async (permiso, p, motivo) => {
    const { f } = await facturas(permiso, factura(p))
    expect(boton('Aprobar')).toBeUndefined()
    expect(boton('Registrar el pago')).toBeUndefined()
    expect(textoDe(f)).toContain(motivo)
  })

  it('límite · una compra partida lo avisa y se puede aprobar igual', async () => {
    const { f } = await facturas('CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', factura({ monto: bob('3000.00'), compraPartida: bob('6000.00') }))
    expect(textoDe(f)).toContain('Bs 6.000,00 en siete días')
    expect(boton('Aprobar')).toBeDefined()
  })
})

describe('Tope de compra', () => {
  const abrir = async (permiso: string, cuerpo: TopesDeCompra) => {
    const http: HttpTestingController = configurarListado([permiso])
    return { http, f: await montarListado(http, TopeDeCompraVigente, TOPES, { cuerpo }) }
  }

  it('límite · sin tope lo dice; quien no tiene el permiso no lo cambia', async () => {
    const { f } = await abrir('CONTABILIDAD_ERP_COMPRAS', { vigente: null, moneda: 'BOB', ultimos: [] })
    expect(textoDe(f)).toContain('Hoy ninguna compra pide una segunda aprobación')
    expect(boton('Fijar un importe')).toBeUndefined()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('aceptado · se propone con su motivo, y vacío no se envía', async () => {
    const { http, f } = await abrir(GRANDE, { vigente: '5000.00', moneda: 'BOB', ultimos: [tope({ estado: 'PROVISORIO', monto: '5000.00' })] })
    expect(textoDe(f)).toContain('Desde Bs 5.000,00')
    expect(textoDe(f)).toContain('Provisorio')
    boton('Proponer otro importe')!.click()
    await esperar(f)
    boton('Proponer')!.click()
    await esperar(f)
    http.expectNone(TOPES)
    expect(textoDe(f)).toContain('Escribí por qué se cambia')
    escribir(f, 'Desde qué importe', '8.000,00')
    escribir(f, 'Desde qué día', '2099-01-01')
    escribir(f, 'Motivo', 'Más ágil')
    await esperar(f)
    boton('Proponer')!.click()
    const pedido = http.expectOne(TOPES)
    expect(pedido.request.body).toEqual({ monto: '8000.00', vigenteDesde: '2099-01-01', motivo: 'Más ágil' })
    pedido.flush({ topeId: 't-9' }, { status: 201, statusText: 'x' })
    await esperar(f)
    http.expectOne(TOPES).flush({ vigente: '5000.00', moneda: 'BOB', ultimos: [tope({ propuestoPorLaSesion: true })] })
    await esperar(f)
    expect(textoDe(f)).toContain('lo confirma otra persona')
    expect(boton('Confirmar')).toBeUndefined()
    expect(boton('Retirar')).toBeDefined()
  })

  const programado = tope({ topeId: 'p', estado: 'PROGRAMADO', monto: '9000.00', vigenteDesde: '2099-01-15' })

  it('límite · con uno programado, quien propone ve qué cancela y el pedido lo nombra', async () => {
    const { http, f } = await abrir(GRANDE, { vigente: '5000.00', moneda: 'BOB', ultimos: [programado] })
    expect(textoDe(f)).toContain('Hay un cambio programado')
    boton('Proponer otro importe')!.click()
    await esperar(f)
    expect(document.querySelector('ap-nuevo-tope')!.textContent).toContain('esto cancela el tope de Bs 9.000,00 programado para el')
    escribir(f, 'Desde qué importe', '1.000,00')
    escribir(f, 'Desde qué día', '2099-01-01')
    escribir(f, 'Motivo', 'Baja')
    await esperar(f)
    boton('Proponer')!.click()
    const pedido = http.expectOne(TOPES)
    expect(pedido.request.body).toMatchObject({ cancelaTopeId: 'p' })
    pedido.flush({ codigo: 'AP-CU211-05', mensaje: 'interno', trazaId: 't' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(document.querySelector('ap-nuevo-tope')!.textContent).toContain('Lo programado cambió')
  })

  it('límite · quien confirma también lo ve, en la fila y al confirmar', async () => {
    const { f } = await abrir(GRANDE, { vigente: '5000.00', moneda: 'BOB', ultimos: [tope({ cancelaTopeId: 'p' }), programado] })
    expect(textoDe(f)).toContain('Al confirmarlo se cancela el tope de Bs 9.000,00')
    boton('Confirmar')!.click()
    await esperar(f)
    expect(document.querySelector('ap-dialogo-de-confirmacion')!.textContent).toContain('Esto cancela el tope de Bs 9.000,00')
  })

  it('límite · si lo programado cambió desde que se propuso, no se ofrece confirmar y se dice por qué', async () => {
    const { f } = await abrir(GRANDE, { vigente: '9000.00', moneda: 'BOB', ultimos: [tope({ cancelaTopeId: 'p' }), { ...programado, estado: 'CONFIRMADO' as const }] })
    expect(boton('Confirmar')).toBeUndefined()
    expect(boton('Descartar')).toBeDefined()
    expect(textoDe(f)).toContain('hay que descartarlo y proponer de nuevo')
  })

  it('aceptado · el cancelado sigue en el historial y dice cuál lo canceló y por qué', async () => {
    const { f } = await abrir(GRANDE, { vigente: '1000.00', moneda: 'BOB', ultimos: [tope({ topeId: 'n', estado: 'CONFIRMADO', monto: '1000.00', motivo: 'Baja urgente', cancelaTopeId: 'p' }), { ...programado, estado: 'CANCELADO' as const }] })
    expect(textoDe(f)).not.toContain('Hay un cambio programado')
    expect(textoDe(f)).toContain('Lo canceló el cambio a Bs 1.000,00: Baja urgente')
  })

  it('error · el rechazo se dice con sus palabras y se vuelve a leer', async () => {
    const { http, f } = await abrir(GRANDE, { vigente: '5000.00', moneda: 'BOB', ultimos: [tope()] })
    boton('Confirmar')!.click()
    await esperar(f)
    boton('Confirmar el importe')!.click()
    const pedido = http.expectOne(`${TOPES}/t-9/resolucion`)
    expect(pedido.request.body).toEqual({ resultado: 'CONFIRMADO' })
    pedido.flush({ codigo: 'AP-CU211-04', mensaje: 'interno', trazaId: 't' }, { status: 422, statusText: 'x' })
    await esperar(f)
    http.expectOne(TOPES).flush({ vigente: '5000.00', moneda: 'BOB', ultimos: [tope({ estado: 'DESCARTADO' })] })
    await esperar(f)
    expect(textoDe(f)).toContain('ya se respondió')
  })
})
