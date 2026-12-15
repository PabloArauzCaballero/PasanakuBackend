import { describe, expect, it } from 'vitest'
import type { TarifarioEnLista } from 'clientes/angular/tarifas/model/tarifarioEnLista'
import { armarEntrada, borradorVacio, exigePreaviso, validar, type BorradorNuevaVersion } from './modelo'

// Synthetic, shaped like the contract (`TarifarioEnLista`); not real tariff data.
const BASE = { tarifarioId: 'base-1', codigo: 'TAR-EJEMPLO', version: 2, nombre: 'Ejemplo', estado: 'VIGENTE', monedaBase: 'BOB', vigenteDesde: '2026-11-01T04:00:00Z', diasPreaviso: 0 } as TarifarioEnLista

const valido = (cambios: Partial<BorradorNuevaVersion> = {}): BorradorNuevaVersion => ({
  ...borradorVacio(),
  nombre: 'Tarifario 2027',
  tipoCambio: 'INCREMENTO',
  diasPreaviso: '30',
  actaComite: 'ACTA-2026-12',
  urlPublicacion: 'https://aportaya.test/tarifario/v3',
  hashDocumento: 'a'.repeat(64),
  canalAviso: 'CORREO',
  ...cambios,
})

describe('nueva versión · validar', () => {
  it('correcto: un borrador completo no tiene errores', () => {
    expect(validar(valido())).toEqual({})
  })

  it('límite: 0 y 90 días, 120/60/30 caracteres y delta negativo con dos decimales pasan', () => {
    expect(validar(valido({ diasPreaviso: '0' }))).toEqual({})
    expect(validar(valido({ diasPreaviso: '90', nombre: 'n'.repeat(120), actaComite: 'a'.repeat(60), canalAviso: 'c'.repeat(30), deltaIngresoEstimado: '-150.00', usuariosImpactados: '0' }))).toEqual({})
  })

  it('límite: una reducción no pide días (los ignora aunque estén mal)', () => {
    expect(validar(valido({ tipoCambio: 'REDUCCION', diasPreaviso: 'x' }))).toEqual({})
  })

  it('inválido: vacío marca cada obligatorio en su campo', () => {
    const e = validar(borradorVacio())
    expect(Object.keys(e).sort()).toEqual(['actaComite', 'canalAviso', 'hashDocumento', 'nombre', 'tipoCambio', 'urlPublicacion'])
  })

  it('inválido: 91 días, 121 caracteres, URL sin esquema, huella de 63, delta sin decimales, usuarios negativos', () => {
    const e = validar(valido({ diasPreaviso: '91', nombre: 'n'.repeat(121), urlPublicacion: 'aportaya.test/x', hashDocumento: 'a'.repeat(63), deltaIngresoEstimado: '1200', usuariosImpactados: '-1' }))
    expect(Object.keys(e).sort()).toEqual(['deltaIngresoEstimado', 'diasPreaviso', 'hashDocumento', 'nombre', 'urlPublicacion', 'usuariosImpactados'])
  })

  it('inválido: URL con esquema que no es web', () => {
    expect(validar(valido({ urlPublicacion: 'javascript:alert(1)' })).urlPublicacion).toBeTruthy()
  })
})

describe('nueva versión · armarEntrada', () => {
  it('correcto: sólo los campos del contrato, con la base y sin opcionales vacíos', () => {
    expect(armarEntrada(BASE, valido())).toEqual({
      tarifarioBaseId: 'base-1',
      nombre: 'Tarifario 2027',
      tipoCambio: 'INCREMENTO',
      diasPreaviso: 30,
      actaComite: 'ACTA-2026-12',
      urlPublicacion: 'https://aportaya.test/tarifario/v3',
      hashDocumento: 'a'.repeat(64),
      canalAviso: 'CORREO',
      permiteRescisionSinCosto: false,
    })
  })

  it('límite: el delta viaja con la moneda de la base (nunca un importe sin moneda) y la reducción manda 0 días', () => {
    const e = armarEntrada({ ...BASE, monedaBase: 'USD' } as TarifarioEnLista, valido({ tipoCambio: 'REDUCCION', deltaIngresoEstimado: '-10.50', usuariosImpactados: '12' }))
    expect(e.diasPreaviso).toBe(0)
    expect(e.deltaIngresoEstimado).toBe('-10.50')
    expect(e.moneda).toBe('USD')
    expect(e.usuariosImpactados).toBe(12)
  })

  it('el preaviso lo exigen sólo INCREMENTO y NUEVO_CONCEPTO, como el servidor', () => {
    expect(['INCREMENTO', 'NUEVO_CONCEPTO', 'REDUCCION', 'ELIMINACION', ''].map(exigePreaviso)).toEqual([true, true, false, false, false])
  })
})
