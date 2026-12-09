import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { DineroMonedaEnum } from 'clientes/angular/nucleo-financiero/model/dinero'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { asentar, boton, configurar, GW, responder, texto } from '../comun/bandeja.apoyo'
import type { VistaDeRecargaOperada } from './dominio/cu10-recargas'
import { FichaDeRecarga } from './ficha-de-recarga'

/**
 * **UI contra HTTP simulado** (no prueba integración con `nucleo-financiero`; la integración real de
 * `verRecargaParaOperacion` está en `CU10BandejaDeRecargasTest`). Datos SINTÉTICOS. Los cuatro estados de una vista que
 * depende de la red (cargando, con datos, no existe, error) y el sin acceso.
 */
const ID = 'aaaaaaaa-0000-4000-8000-000000000001'
const URL = `${GW}/billetera/recargas/${ID}/operacion`
const d = (monto: string) => ({ monto, moneda: DineroMonedaEnum.Bob })
const ORDEN = {
  ordenRecargaId: ID,
  cuentaBilleteraId: 'aaaaaaaa-0000-4000-8000-000000000002',
  estado: 'PENDIENTE',
  medio: 'QR',
  bruto: d('500.00'),
  acreditara: d('495.00'),
  solicitadaEn: '2026-12-08T12:00:00Z',
  expiraEn: '2026-12-08T12:30:00Z',
  acreditadaEn: null,
}
const ASIENTO = 'cccccccc-0000-4000-8000-000000000003'
const vista = (p: Partial<VistaDeRecargaOperada> & { estado?: string } = {}): VistaDeRecargaOperada => ({
  orden: { ...ORDEN, estado: p.estado ?? 'PENDIENTE', acreditadaEn: p.estado === 'ACREDITADA' ? '2026-12-08T12:05:00Z' : null },
  asientoContableId: p.asientoContableId ?? null,
  ...(p.asiento ? { asiento: p.asiento } : {}),
  discrepancias: p.discrepancias ?? [],
})

async function montarFicha(permisos = ['RECARGA_VER']) {
  TestBed.inject(Sesion).abrir('t', permisos, 'r')
  const f = TestBed.createComponent(FichaDeRecarga)
  f.componentRef.setInput('ordenId', ID)
  f.detectChanges()
  await f.whenStable()
  return f
}

const linea = (cuenta: string, debe: string, haber: string) => ({ cuenta, debe: d(debe), haber: d(haber) })

describe('FichaDeRecarga · [UI contra HTTP simulado] CU-10', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const pedido = () => http.expectOne((r) => r.url === URL)

  it('cargando: lo dice mientras espera, y pide la ficha de la orden fijada por la ruta', async () => {
    const f = await montarFicha()
    expect(texto(f)).toContain('Cargando la recarga…')
    const p = pedido()
    expect(p.request.method).toBe('GET')
    await responder(f, p, vista())
  })

  it('con datos: la orden, los importes con su moneda y que todavía no hay asiento ni discrepancias', async () => {
    const f = await montarFicha()
    await responder(f, pedido(), vista())
    const t = texto(f)
    expect(t).toContain('PENDIENTE')
    expect(t).toContain('Bs')
    expect(t).toContain(ID)
    expect(t).toContain('Todavía no hay asiento')
    expect(t).toContain('El banco no dejó ninguna discrepancia')
    expect(t).not.toContain('Cargando la recarga')
  })

  it('acreditada con asiento: lo muestra enlazado', async () => {
    const f = await montarFicha()
    await responder(f, pedido(), vista({ estado: 'ACREDITADA', asientoContableId: ASIENTO }))
    expect(texto(f)).toContain('Enlazado')
    expect(texto(f)).toContain(ASIENTO)
    expect(texto(f)).not.toContain('descuadre')
  })

  it('con líneas que cuadran: las muestra con su moneda y la marca «Balanceado»', async () => {
    const f = await montarFicha()
    await responder(
      f,
      pedido(),
      vista({ estado: 'ACREDITADA', asientoContableId: ASIENTO, asiento: { lineas: [linea('1.1.01', '495.00', '0.00'), linea('2.1.01', '0.00', '495.00')] } }),
    )
    expect(texto(f)).toContain('1.1.01')
    expect(texto(f)).toContain('Balanceado')
    expect(texto(f)).not.toContain('no cuadra')
  })

  it('inválido: líneas que NO cuadran (debe ≠ haber) avisan del descuadre, no muestran la marca', async () => {
    const f = await montarFicha()
    await responder(
      f,
      pedido(),
      vista({ estado: 'ACREDITADA', asientoContableId: ASIENTO, asiento: { lineas: [linea('1.1.01', '495.00', '0.00'), linea('2.1.01', '0.00', '494.99')] } }),
    )
    expect(texto(f)).toContain('El asiento no cuadra')
    expect(texto(f)).not.toContain('Balanceado')
  })

  it('límite: asiento enlazado pero sin líneas también es descuadre', async () => {
    const f = await montarFicha()
    await responder(f, pedido(), vista({ estado: 'ACREDITADA', asientoContableId: ASIENTO, asiento: { lineas: [] } }))
    expect(texto(f)).toContain('El asiento no cuadra')
  })

  it('límite: acreditada SIN asiento es un descuadre y lo dice, no lo esconde', async () => {
    const f = await montarFicha()
    await responder(f, pedido(), vista({ estado: 'ACREDITADA' }))
    expect(texto(f)).toContain('descuadre entre la billetera y el mayor')
  })

  it('discrepancias: cada una dice qué pasó en llano, no el código crudo', async () => {
    const f = await montarFicha()
    await responder(f, pedido(), vista({ discrepancias: [{ tipo: 'MONTO_DISTINTO', detectadaEn: '2026-12-08T12:10:00Z' }] }))
    expect(texto(f)).toContain('El banco informa un importe distinto del de la orden')
    expect(texto(f)).not.toContain('MONTO_DISTINTO')
  })

  it('vacío que orienta: 404 ⇒ la orden no existe y qué hacer, sin mensaje crudo', async () => {
    const f = await montarFicha()
    await responder(f, pedido(), { codigo: 'AP-CU10-09', mensaje: 'crudo', trazaId: 't' }, 404)
    expect(texto(f)).toContain('No encontramos esa recarga.')
    expect(texto(f)).toContain('volvé a la bandeja')
    expect(texto(f)).not.toContain('crudo')
  })

  it('sin acceso: 403 ⇒ «sin acceso» y nada más', async () => {
    const f = await montarFicha()
    await responder(f, pedido(), { codigo: 'AP-GW-403', mensaje: 'crudo', trazaId: 't' }, 403)
    expect(texto(f)).toContain('No tenés acceso a esta recarga.')
    expect(texto(f)).not.toContain('crudo')
  })

  it('error: 500 ⇒ accionable, con código de seguimiento y sin el mensaje del backend; «Volver a intentar» repite el pedido', async () => {
    const f = await montarFicha()
    await responder(f, pedido(), { codigo: 'AP-GW-500', mensaje: 'crudo del backend', trazaId: 'traza-1' }, 500)
    expect(texto(f)).toContain('No pudimos cargar la recarga.')
    expect(texto(f)).toContain('traza-1')
    expect(texto(f)).not.toContain('crudo del backend')
    boton(f, 'Volver a intentar')!.click()
    await asentar(f)
    await responder(f, pedido(), vista({ estado: 'ACREDITADA', asientoContableId: ASIENTO }))
    expect(texto(f)).toContain('ACREDITADA')
  })
})
