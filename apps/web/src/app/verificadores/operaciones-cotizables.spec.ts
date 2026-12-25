import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { importeDe, OPERACIONES } from './operaciones-cotizables'

type Bloque = { tabla: string; filas: Record<string, unknown>[] }
const SEMILLA = join(__dirname, '../../../../../infra/seeders/minimos/04-tarifario.json')
const { bloques } = JSON.parse(readFileSync(SEMILLA, 'utf8')) as { bloques: Bloque[] }
const activas = (tabla: string) => bloques.filter((b) => b.tabla === tabla).flatMap((b) => b.filas).filter((f) => f['activo'] === true)

/** Condición 145: la pantalla pedía hechos que el tarifario no tiene y mostraba un costo falso. */
describe('operaciones que cotiza el simulador', () => {
  const hechos = activas('catalogo_hecho_generador').map((f) => f['codigo'])
  const conTarifa = activas('concepto_tarifa')
    .filter((f) => (f['tarifario_id'] as { codigo: string }).codigo === 'GENERAL')
    .map((f) => (f['hecho_generador_id'] as { codigo: string }).codigo)

  it('la semilla se pudo leer', () => {
    expect(hechos.length).toBeGreaterThan(0)
    expect(conTarifa.length).toBeGreaterThan(0)
  })

  it.each(OPERACIONES.map((o) => o.hecho))('%s está en el catálogo de hechos y tiene tarifa en GENERAL', (hecho) => {
    expect(hechos).toContain(hecho)
    expect(conTarifa).toContain(hecho)
  })

  it.each(OPERACIONES.map((o) => o.referencia))('el tipo de referencia %s no es un hecho del tarifario', (referencia) => {
    expect(hechos).not.toContain(referencia)
  })
})

describe('importe escrito a mano', () => {
  it.each([['1500', '1500.00'], ['1500,5', '1500.50'], [' 0.01 ', '0.01'], ['007', '7.00'], ['999999999999.99', '999999999999.99']])('%s → %s', (escrito, importe) => {
    expect(importeDe(escrito)).toBe(importe)
  })
  it.each(['', '0', '0,00', '-5', '1.234', '1.500,00', '1e3', 'abc', '.5', '1000000000000'])('«%s» no es un importe', (escrito) => {
    expect(importeDe(escrito)).toBe('')
  })
})
