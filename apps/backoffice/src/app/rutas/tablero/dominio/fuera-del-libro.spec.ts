import { describe, expect, it } from 'vitest'
import definiciones from '../../../../../../../infra/seeders/minimos/23-indicadores-tableros.json'
import { ESPERADOS_COMERCIAL, ESPERADOS_FINANCIERO, FUERA_DEL_LIBRO } from './catalogo-de-tableros'

type Fila = { codigo?: string; fuente?: string }
/** La fuente que declara la definición vigente de cada indicador: la última versión pisa a la anterior. */
const FUENTE = new Map((definiciones.bloques as { filas: Fila[] }[]).flatMap((b) => b.filas).filter((f) => f.codigo && f.fuente).map((f) => [f.codigo!, f.fuente!]))
/** Cantidades y días: no son dinero, así que nadie los confunde con un dato del libro. */
const NO_SON_DINERO = ['RETIROS_PENDIENTES', 'DIFERENCIAS_CON_PROVEEDOR', 'TURNOS_NORMALES', 'TURNOS_CIERRE_CICLO', 'ENTREGAS_PENDIENTES', 'TIEMPO_TURNO_DESEMBOLSO', 'USUARIOS_NUEVOS', 'USUARIOS_ACTIVOS', 'RETENCION_60D', 'GRUPOS_NUEVOS', 'GRUPOS_COMPLETOS', 'DIAS_LLENADO_GRUPO']

/** Importes que se ven en los tableros por área y no están en las dos listas de arriba. */
const DINERO_DE_LAS_AREAS = ['POR_COBRAR_VENCIDO', 'POR_PAGAR_VENCIDO', 'PRESUPUESTO_CONSUMIDO']

describe('lo que no sale del libro contable', () => {
  it('la marca coincide con la fuente que declara cada definición: ni falta ni sobra', () => {
    const esperados = [...[...ESPERADOS_FINANCIERO, ...ESPERADOS_COMERCIAL].map((e) => e.codigo), ...DINERO_DE_LAS_AREAS]
    expect(esperados.filter((c) => !FUENTE.has(c))).toEqual([])
    const deOtroRegistro = esperados.filter((c) => !FUENTE.get(c)!.includes('asiento_contable') && !NO_SON_DINERO.includes(c))
    expect([...deOtroRegistro].sort()).toEqual([...FUERA_DEL_LIBRO].sort())
  })
})
