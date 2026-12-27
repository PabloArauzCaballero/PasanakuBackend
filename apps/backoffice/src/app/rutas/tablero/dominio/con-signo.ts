import { periodoAnterior, periodoEnPalabras, type Evolucion } from './evolucion'
import { variacionEnPalabras, type IndicadorPublicado, type Tarjeta } from './indicadores'

/** Los que pueden dar negativo, y los que además tienen que dar cero. */
const TIENEN_QUE_DAR_CERO = new Set(['DIFERENCIA_DE_CUSTODIA', 'DIFERENCIA_CON_LO_EN_CAMINO'])
const CON_SIGNO = new Set([...TIENEN_QUE_DAR_CERO, 'RESULTADO', 'NEGATIVO_PERSONAS', 'NEGATIVO_GRUPOS', 'NEGATIVO_FONDO', 'NEGATIVO_SIN_IDENTIFICAR', 'NEGATIVO_NEGOCIOS'])

/** Que sobre tampoco está bien: por eso las dos se marcan. Se mira el texto, sin pasar por `number`. */
export function diferencia(i: IndicadorPublicado): Tarjeta['diferencia'] {
  if (i.codigo.startsWith('NEGATIVO_')) return 'negativo'
  if (!TIENEN_QUE_DAR_CERO.has(i.codigo)) return undefined
  return !/[1-9]/.test(i.valor!) ? 'cuadra' : i.valor!.startsWith('-') ? 'falta' : 'sobra'
}

/**
 * En un importe con signo el porcentaje se lee al revés: un faltante que baja de 800 a 400 daría «50 % más». Se muestra el importe
 * anterior, salvo que se haya medido con otra fórmula.
 */
export function variacion(i: IndicadorPublicado, e: Evolucion, periodo: string): string {
  if (!CON_SIGNO.has(i.codigo)) return variacionEnPalabras(i.variacionPeriodoAnterior)
  const anterior = e.puntos.at(-2)
  const esElAnterior = anterior?.periodo === periodoEnPalabras(periodoAnterior(periodo))
  return esElAnterior && anterior.valor !== undefined && !e.puntos.at(-1)!.corte ? `Período anterior: ${anterior.texto}` : variacionEnPalabras(undefined)
}
