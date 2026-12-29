import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, UrlTree, type CanMatchFn } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../nucleo/sesion'
import { rutasOperacion } from './operacion.routes'

/** Cada ruta nueva del lote L1 monta solo con el permiso que su contrato exige (y redirige sin él). */
function pasa(path: string, permisos: string[]): boolean {
  TestBed.inject(Sesion).abrir('t', permisos, 'r')
  const guardas = (rutasOperacion.find((r) => r.path === path)?.canMatch ?? []) as CanMatchFn[]
  expect(guardas.length).toBeGreaterThan(0)
  return guardas.every((g) => TestBed.runInInjectionContext(() => g({}, [], {} as never)) === true)
}

describe('rutasOperacion · permisos del contrato (lote L1)', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([])] }))

  it.each([
    ['recargas', 'RECARGA_VER'],
    ['recargas/:ordenId', 'RECARGA_VER'],
    ['retiros-pendientes', 'AUDITORIA_LEER'],
    ['custodia', 'AUDITORIA_LEER'],
    ['cierres-diarios', 'AUDITORIA_LEER'],
    ['reversos', 'AUDITORIA_LEER'],
    ['reembolsos-por-devolver', 'AUDITORIA_LEER'],
    ['reembolsos-por-devolver', 'TESORERIA_OPERAR'],
    ['repartos', 'TESORERIA_OPERAR'],
    ['desembolsos', 'AUDITORIA_LEER'],
    ['desembolsos', 'ENTREGA_EJECUTAR'],
    ['entregas', 'ENTREGA_EJECUTAR'],
    ['entregas', 'ENTREGA_AUTORIZAR'],
    ['entregas-detenidas', 'ENTREGA_EJECUTAR'],
    ['entregas-detenidas', 'ENTREGA_AUTORIZAR'],
    ['entregas-detenidas', 'AUDITORIA_LEER'],
  ])('%s monta con %s', (path, permiso) => {
    expect(pasa(path, [permiso])).toBe(true)
  })

  it('F2.L4.M01: no hay ruta de aprobación de retiros; la única es la lista de solo lectura (condición 133)', () => {
    expect(rutasOperacion.map((r) => r.path).filter((p) => /retiro/.test(p ?? ''))).toEqual(['retiros-pendientes'])
  })

  it('sin el permiso no monta: redirige al tablero', () => {
    TestBed.inject(Sesion).abrir('t', ['RECLAMO_VER'], 'r')
    const guarda = (rutasOperacion.find((r) => r.path === 'desembolsos')!.canMatch as CanMatchFn[])[0]!
    expect(TestBed.runInInjectionContext(() => guarda({}, [], {} as never))).toBeInstanceOf(UrlTree)
    expect(pasa('custodia', ['RECLAMO_VER'])).toBe(false)
    expect(pasa('entregas-detenidas', ['RECLAMO_VER'])).toBe(false)
    expect(pasa('repartos', ['AUDITORIA_LEER', 'ENTREGA_EJECUTAR'])).toBe(false)
  })

  it('las recargas (bandeja y ficha) no montan con otro permiso: redirigen al tablero', () => {
    expect(pasa('recargas', ['AUDITORIA_LEER'])).toBe(false)
    expect(pasa('recargas/:ordenId', ['AUDITORIA_LEER'])).toBe(false)
    const guarda = (rutasOperacion.find((r) => r.path === 'recargas/:ordenId')!.canMatch as CanMatchFn[])[0]!
    expect(TestBed.runInInjectionContext(() => guarda({}, [], {} as never))).toBeInstanceOf(UrlTree)
  })

  it('la mesa de entrega no monta solo con lectura de auditoría (no es una bandeja: escribe)', () => {
    expect(pasa('entregas', ['AUDITORIA_LEER'])).toBe(false)
  })
})
