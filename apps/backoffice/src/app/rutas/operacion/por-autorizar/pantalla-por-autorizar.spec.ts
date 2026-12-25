import type { HttpTestingController, TestRequest } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, boton, configurar, GW, montar, texto } from '../comun/bandeja.apoyo'
import { PantallaPorAutorizar } from './pantalla-por-autorizar'

/** Datos SINTÉTICOS con la forma de los contratos (nucleo-financiero 3.13.0, tarifas 5.5.0, aportes 2.4.0). Backend simulado. */
const ID = (n: number) => `00000000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`
const reverso = (p: object = {}) => ({
  solicitudId: ID(1), transaccionOriginalId: ID(2), tipoDeTransaccion: 'APORTE_A_GRUPO', ocurridaEn: '2026-12-20T15:00:00Z', tipo: 'ERROR_OPERATIVO', motivo: 'Se cobró dos veces la misma cuota.', solicitadaPor: ID(3), solicitadaEn: '2026-12-21T15:00:00Z',
  monto: '300.00', moneda: 'BOB', dejaRestitucion: false, contraAsiento: [{ cuentaCodigo: '2.1.01', cuentaNombre: 'Saldo de grupos', debe: '300.00', haber: '0.00' }, { cuentaCodigo: '2.1.02', cuentaNombre: 'Saldo de personas', debe: '0.00', haber: '300.00' }], ...p,
})
const comision = (p: object = {}) => ({
  devolucionId: ID(4), devengoId: ID(5), motivo: 'RECLAMO_PROCEDENTE', detalle: 'Reclamo aceptado', forma: 'ABONO_BILLETERA', solicitadaPor: ID(3), solicitadaEn: '2026-12-21T15:00:00Z', monto: '10.00', moneda: 'BOB', cobrado: '18.00', yaDevuelto: '5.00', queda: '13.00', ...p,
})
const reembolso = (p: object = {}) => ({
  reembolsoId: ID(6), pagoId: ID(7), motivo: 'DUPLICADO', solicitadoPor: ID(3), solicitadoEn: '2026-12-21T15:00:00Z', monto: '40.00', moneda: 'BOB', montoDelPago: '100.00', otrosReembolsos: '35.00', queda: '25.00', ...p,
})
const RUTAS = { reversos: `${GW}/billetera/reversos/pendientes`, comisiones: `${GW}/comisiones/devoluciones/pendientes`, reembolsos: `${GW}/pagos/reembolsos/pendientes` }

describe('Devoluciones por autorizar · CU-14, CU-19 y CU-33', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  const pedido = (clase: keyof typeof RUTAS): TestRequest => http.expectOne((r) => r.method === 'GET' && r.url === RUTAS[clase])
  async function abrir(cuerpos: Partial<Record<keyof typeof RUTAS, object[]>> = {}): Promise<ComponentFixture<PantallaPorAutorizar>> {
    const f = await montar(PantallaPorAutorizar, ['REVERSO_AUTORIZAR'])
    for (const c of ['reversos', 'comisiones', 'reembolsos'] as const) pedido(c).flush({ items: cuerpos[c] ?? [] })
    await asentar(f)
    return f
  }
  /** Los botones de las tarjetas: los diálogos cerrados también están en el DOM. */
  const enTarjeta = (f: ComponentFixture<unknown>, nombre: string) =>
    [...(f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('ap-tarjeta-de-pendiente button')].find((b) => b.textContent?.trim() === nombre)
  const enDialogo = (f: ComponentFixture<unknown>, nombre: string) =>
    [...(f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('dialog button')].find((b) => b.textContent?.trim() === nombre && b.closest('dialog')?.open)!

  it('correcto · muestra las tres clases con importe, motivo, asiento y lo que queda', async () => {
    const f = await abrir({ reversos: [reverso()], comisiones: [comision()], reembolsos: [reembolso()] })
    const t = texto(f)
    for (const x of ['Error operativo', 'Se cobró dos veces la misma cuota.', 'Reclamo a favor de la persona', 'Ya se devolvió', 'Pago duplicado', 'Queda del pago después de este', '2.1.01 · Saldo de grupos']) expect(t).toContain(x)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · vacío en las tres: cada una lo dice', async () => {
    const f = await abrir()
    for (const x of ['No hay reversos esperando.', 'No hay comisiones por devolver.', 'No hay reembolsos esperando.']) expect(texto(f)).toContain(x)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('error · un servicio caído no esconde a los otros, y se puede reintentar', async () => {
    const f = await montar(PantallaPorAutorizar, ['REVERSO_AUTORIZAR'])
    pedido('comisiones').flush({}, { status: 503, statusText: 'x' })
    pedido('reversos').flush({ items: [reverso()] })
    pedido('reembolsos').flush({ items: [] })
    await asentar(f)
    expect(texto(f)).toContain('No pudimos cargar las comisiones.')
    expect(texto(f)).toContain('Se cobró dos veces la misma cuota.')
    boton(f, 'Volver a intentar')!.click()
    await asentar(f)
    pedido('comisiones').flush({ items: [comision()] })
    await asentar(f)
    expect(texto(f)).toContain('Reclamo aceptado')
  })

  it('correcto · autorizar pide confirmación, manda un solo pedido y lo saca de la lista', async () => {
    const f = await abrir({ reversos: [reverso()] })
    enTarjeta(f, 'Autorizar')!.click()
    await asentar(f)
    http.expectNone((r) => r.method === 'POST')
    expect(texto(f)).toContain('Vas a autorizar Bs 300,00.')
    const confirmar = enDialogo(f, 'Autorizar')
    confirmar.click()
    confirmar.click()
    await asentar(f)
    http.expectOne((r) => r.method === 'POST' && r.url === `${GW}/billetera/reversos/${ID(1)}/autorizacion`).flush({}, { status: 201, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Listo: quedó autorizado.')
    expect(texto(f)).toContain('No hay reversos esperando.')
  })

  it('invalido · el servidor lo rechaza: dice por qué en esa tarjeta y sigue en la lista', async () => {
    const f = await abrir({ reembolsos: [reembolso()] })
    enTarjeta(f, 'Autorizar')!.click()
    await asentar(f)
    enDialogo(f, 'Autorizar').click()
    await asentar(f)
    http.expectOne((r) => r.url === `${GW}/pagos/reembolsos/${ID(6)}/aprobacion`).flush({ codigo: 'AP-CU19-03', mensaje: 'interno' }, { status: 422, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Ese reembolso ya se resolvió. Actualizá la lista.')
    expect(texto(f)).not.toContain('interno')
    expect(enTarjeta(f, 'Autorizar')).toBeDefined()
  })

  it('límite · si la pidió uno mismo no se ofrece autorizar, se dice por qué y se puede retirar; con parte, ninguna de las dos', async () => {
    const f = await abrir({ reversos: [reverso({ impedimento: 'LA_PEDISTE' })] })
    expect(texto(f)).toContain('La pediste vos: la firma otra persona.')
    expect(enTarjeta(f, 'Autorizar')).toBeUndefined()
    expect(enTarjeta(f, 'Retirar mi pedido')).toBeDefined()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · con parte en la operación, ni autorizar ni rechazar', async () => {
    const f = await abrir({ reversos: [reverso({ impedimento: 'TENES_PARTE' })], comisiones: [comision({ impedimento: 'TENES_PARTE' })] })
    expect(texto(f)).toContain('Tenés parte en esta operación')
    expect(enTarjeta(f, 'Autorizar')).toBeUndefined()
    expect(enTarjeta(f, 'Rechazar')).toBeUndefined()
  })

  it('límite · si no queda nada por devolver no se autoriza, pero sí se puede rechazar', async () => {
    const f = await abrir({ comisiones: [comision({ impedimento: 'NO_QUEDA' })] })
    expect(texto(f)).toContain('Este importe es más de lo que queda por devolver.')
    expect(enTarjeta(f, 'Autorizar')).toBeUndefined()
    expect(enTarjeta(f, 'Rechazar')).toBeDefined()
  })

  const escribir = (f: ComponentFixture<unknown>, motivo: string) => {
    const area = (f.nativeElement as HTMLElement).querySelector<HTMLTextAreaElement>('dialog[open] textarea')!
    area.value = motivo
    area.dispatchEvent(new Event('input'))
  }
  const MOTIVO = 'El cobro estaba bien hecho, no corresponde.'

  it.each([
    ['reversos', { reversos: [reverso()] }, `/billetera/reversos/${ID(1)}/rechazo`, 'se puede volver a pedir'],
    ['comisiones', { comisiones: [comision()] }, `/comisiones/devoluciones/${ID(4)}/rechazo`, 'avisá a quien lo atiende'],
    ['reembolsos', { reembolsos: [reembolso()] }, `/pagos/reembolsos/${ID(6)}/rechazo`, 'la cuota sigue como está'],
  ] as const)('rechazar %s · exige un motivo de 20 letras, dice qué pasa y manda un solo pedido', async (_, cuerpos, ruta, explica) => {
    const f = await abrir(cuerpos as never)
    enTarjeta(f, 'Rechazar')!.click()
    await asentar(f)
    expect(f.nativeElement.querySelector('dialog[open]').textContent).toContain(explica)
    escribir(f, 'no va')
    enDialogo(f, 'Rechazar').click()
    await asentar(f)
    http.expectNone((r) => r.method === 'POST')
    expect(texto(f)).toContain('Contá por qué, con al menos 20 letras.')
    escribir(f, MOTIVO)
    enDialogo(f, 'Rechazar').click()
    enDialogo(f, 'Rechazar').click()
    await asentar(f)
    const p = http.expectOne((r) => r.method === 'POST' && r.url === `${GW}${ruta}`)
    expect(p.request.body).toEqual({ motivo: MOTIVO })
    p.flush(null, { status: 204, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Listo: quedó rechazado.')
    expect(f.nativeElement.querySelectorAll('ap-tarjeta-de-pendiente')).toHaveLength(0)
  })

  it('correcto · lo propio se retira con sus palabras, y si otra persona ganó, lo dice', async () => {
    const f = await abrir({ reembolsos: [reembolso({ impedimento: 'LA_PEDISTE' })] })
    expect(enTarjeta(f, 'Rechazar')).toBeUndefined()
    enTarjeta(f, 'Retirar mi pedido')!.click()
    await asentar(f)
    expect(f.nativeElement.querySelector('dialog[open]').textContent).toContain('Por qué lo retirás')
    escribir(f, MOTIVO)
    enDialogo(f, 'Retirar').click()
    await asentar(f)
    http.expectOne((r) => r.url === `${GW}/pagos/reembolsos/${ID(6)}/rechazo`).flush({ codigo: 'AP-CU19-03', mensaje: 'interno' }, { status: 422, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Ese reembolso ya se resolvió. Actualizá la lista.')
  })

  it('ver más sigue desde el cursor y suma filas', async () => {
    const f = await montar(PantallaPorAutorizar, ['REVERSO_AUTORIZAR'])
    pedido('reversos').flush({ items: [reverso()], proximoDespuesDe: '2026-12-21T15:00:00Z', proximoDespuesDeId: ID(1) })
    pedido('comisiones').flush({ items: [] })
    pedido('reembolsos').flush({ items: [] })
    await asentar(f)
    boton(f, 'Ver más')!.click()
    await asentar(f)
    const p = pedido('reversos')
    expect(p.request.params.get('despuesDeId')).toBe(ID(1))
    p.flush({ items: [reverso({ solicitudId: ID(8), motivo: 'Otro motivo distinto.' })] })
    await asentar(f)
    expect(f.nativeElement.querySelectorAll('ap-tarjeta-de-pendiente')).toHaveLength(2)
    expect(boton(f, 'Ver más')).toBeUndefined()
  })
})
