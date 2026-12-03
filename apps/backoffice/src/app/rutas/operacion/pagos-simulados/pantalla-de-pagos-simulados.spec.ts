import type { HttpTestingController, TestRequest } from '@angular/common/http/testing'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { boton, configurar, filasDe, GW, texto } from '../comun/bandeja.apoyo'
import type { PagoSimulado } from './dominio/pagos-simulados'
import { PantallaDePagosSimulados } from './pantalla-de-pagos-simulados'

/**
 * **UI contra HTTP simulado** (regla 65) de `listarPagosSimuladosDelGrupo` y `emitirAvisosSimuladosDelGrupo` (EJEC-18).
 * Datos SINTÉTICOS. La integración real (CU-100 verificando la firma) la prueban los tests de aportes, no esta spec.
 */
const GRUPO = '10000000-0000-4000-8000-000000000001'
const P1 = '20000000-0000-4000-8000-000000000001'
const P2 = '20000000-0000-4000-8000-000000000002'
const A = 'a0000000-0000-4000-8000-00000000000a'
const B = 'b0000000-0000-4000-8000-00000000000b'
const C = 'c0000000-0000-4000-8000-00000000000c'
const pago = (pagoId: string, periodoId: string, estadoAviso: string): PagoSimulado => ({
  pagoId, obligacionId: pagoId, periodoId, monto: { monto: '300.00', moneda: 'BOB' } as PagoSimulado['monto'], estadoAviso: estadoAviso as PagoSimulado['estadoAviso'],
})
const PAGOS = { items: [pago(A, P1, 'SIN_AVISO'), pago(B, P1, 'SIN_AVISO'), pago(C, P2, 'PROCESADO')] }
const GRUPOS = [{ grupoId: GRUPO, codigo: 'GRP-PRUEBA', nombre: 'Grupo sintético', estado: 'EN_CURSO', montoAporte: '300.00', moneda: 'BOB', periodicidad: 'MENSUAL', cuposTotales: 3, cuposOcupados: 3 }]

describe('PantallaDePagosSimulados · [UI contra HTTP simulado] EJEC-18', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  type F = ComponentFixture<PantallaDePagosSimulados>
  const grupos = () => http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/grupos/backoffice`)
  const listado = () => http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/qr/simulador/grupos/${GRUPO}/pagos`)
  const lote = () => http.expectOne((r) => r.method === 'POST' && r.url === `${GW}/qr/simulador/grupos/${GRUPO}/avisos-de-pago`)
  /** HttpClient cuenta para la estabilidad: se espera recién cuando no queda ningún pedido sin responder. */
  async function contestar(f: F, p: TestRequest, cuerpo: object, estado = 200) {
    p.flush(cuerpo, { status: estado, statusText: 'x' })
    await new Promise((r) => setTimeout(r, 0))
    TestBed.tick()
    f.detectChanges()
  }
  async function quieta(f: F) {
    await f.whenStable()
    f.detectChanges()
  }
  async function abrir(permisos = ['ver:operacion', 'ADMIN_PLATAFORMA']): Promise<F> {
    TestBed.inject(Sesion).abrir('t', permisos, 'r')
    const f = TestBed.createComponent(PantallaDePagosSimulados)
    f.detectChanges()
    await contestar(f, grupos(), GRUPOS)
    await quieta(f)
    return f
  }
  async function conPagos(f: F, cuerpo: object, estado = 200) {
    f.componentInstance['grupoId'].set(GRUPO)
    TestBed.tick()
    await contestar(f, listado(), cuerpo, estado)
    await quieta(f)
  }

  it('correcto: rótulo de prueba siempre; elegir grupo lista el primer periodo; «todos» manda alcance TODOS y muestra el resultado', async () => {
    const f = await abrir()
    expect(texto(f)).toContain('Entorno de prueba: pagos simulados')
    expect(texto(f)).toContain('Elegí un grupo para ver sus pagos')
    await conPagos(f, PAGOS)
    expect(filasDe<PagoSimulado>(f)?.map((p) => p.pagoId)).toEqual([A, B])
    boton(f, 'Simular todos los pendientes')!.click()
    f.detectChanges()
    const pedido = lote()
    expect(pedido.request.body).toEqual({ periodoId: P1, alcance: 'TODOS' })
    // Doble clic mientras viaja: el botón está bloqueado y no sale un segundo POST.
    expect(boton(f, 'Simular todos los pendientes')!.disabled).toBe(true)
    boton(f, 'Simular todos los pendientes')!.click()
    http.expectNone((r) => r.method === 'POST' && r !== pedido.request)
    await contestar(f, pedido, { resultados: [{ pagoId: A, estado: 'PROCESADO' }, { pagoId: B, estado: 'PROCESADO' }] })
    expect(texto(f)).toContain('Resultado del último envío')
    expect(texto(f)).toContain('Confirmado')
    await contestar(f, listado(), { items: [pago(A, P1, 'PROCESADO'), pago(B, P1, 'PROCESADO'), pago(C, P2, 'PROCESADO')] })
    await quieta(f)
    expect(boton(f, 'Simular todos los pendientes')!.disabled).toBe(true)
    expect(texto(f)).toContain('No queda ningún pago esperando aviso')
  })

  it('límite: la selección manda SELECCION con los ids como arreglo; repetir muestra DUPLICADO como «no se duplicó»', async () => {
    const f = await abrir()
    await conPagos(f, PAGOS)
    expect(boton(f, 'Simular el pago elegido')!.disabled).toBe(true)
    f.componentInstance['elegidos'].set([A])
    f.detectChanges()
    boton(f, 'Simular el pago elegido')!.click()
    const pedido = lote()
    expect(pedido.request.body).toEqual({ periodoId: P1, alcance: 'SELECCION', pagoIds: [A] })
    await contestar(f, pedido, { resultados: [{ pagoId: A, estado: 'DUPLICADO' }] })
    await contestar(f, listado(), PAGOS)
    await quieta(f)
    expect(texto(f)).toContain('Ya tenía un aviso (no se duplicó)')
  })

  it('vacío: grupo sin pagos con orden simulada se explica y no hay acciones', async () => {
    const f = await abrir()
    await conPagos(f, { items: [] })
    expect(texto(f)).toContain('Este grupo no tiene pagos esperando a la pasarela simulada.')
    expect(texto(f)).toContain('Aparecen cuando alguien paga una cuota con la pasarela simulada activa.')
    expect(texto(f)).toContain('Si aportes se reinició')
    expect(boton(f, 'Simular todos los pendientes')).toBeUndefined()
  })

  it('inválido: 404 (entorno sin pasarela simulada) ⇒ lo dice y no ofrece acciones, sin el crudo', async () => {
    const f = await abrir()
    await conPagos(f, { codigo: 'AP-GW-404', mensaje: 'crudo' }, 404)
    expect(texto(f)).toContain('Este entorno no tiene pasarela simulada')
    expect(boton(f, 'Simular todos los pendientes')).toBeUndefined()
    expect(texto(f)).not.toContain('crudo')
  })

  it('inválido: 422 del lote ⇒ texto propio y accionable, sin el crudo del servidor', async () => {
    const f = await abrir()
    await conPagos(f, PAGOS)
    boton(f, 'Simular todos los pendientes')!.click()
    await contestar(f, lote(), { codigo: 'AP-CU100-12', mensaje: 'crudo del servidor', trazaId: 't' }, 422)
    await contestar(f, listado(), PAGOS)
    await quieta(f)
    expect(texto(f)).toContain('El aviso no pasó la verificación de firma')
    expect(texto(f)).not.toContain('crudo del servidor')
  })

  it('sin permiso: sin ADMIN_PLATAFORMA no hay selector ni acciones, solo la explicación (el 403 del servidor es la barrera)', async () => {
    const f = await abrir(['ver:operacion'])
    expect(texto(f)).toContain('Simular pagos es de quien administra la plataforma.')
    expect(boton(f, 'Simular todos los pendientes')).toBeUndefined()
    http.expectNone(`${GW}/qr/simulador/grupos/${GRUPO}/pagos`)
  })

  it('correcto: con ?grupo= (enlace desde el detalle del grupo) llega preelegido y pide sus pagos sin tocar nada', async () => {
    TestBed.inject(Sesion).abrir('t', ['ver:operacion', 'ADMIN_PLATAFORMA'], 'r')
    const f = TestBed.createComponent(PantallaDePagosSimulados)
    f.componentRef.setInput('grupo', GRUPO)
    f.detectChanges()
    await contestar(f, grupos(), GRUPOS)
    await contestar(f, listado(), PAGOS)
    await quieta(f)
    expect(filasDe<PagoSimulado>(f)?.map((p) => p.pagoId)).toEqual([A, B])
  })
})
