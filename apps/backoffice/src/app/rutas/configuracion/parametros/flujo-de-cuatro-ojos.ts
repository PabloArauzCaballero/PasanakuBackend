import type { Tono } from '@aportaya/ui/tono/tono'
import type { ParametroFinanciero, VersionDeParametro } from '../dominio/cu132-parametros'

/**
 * L10 · El estado que ve el operador. La base guarda tres (PROPUESTA, APROBADA, RECHAZADA); «aplicada» no se guarda:
 * es una APROBADA cuya vigencia ya empezó. Supuesto A2 del plan, a confirmar con Pablo.
 */
export type EstadoVisible = 'PENDIENTE' | 'APROBADA' | 'APLICADA' | 'RECHAZADA'

export const TONO_VISIBLE: Record<EstadoVisible, Tono> = { PENDIENTE: 'aviso', APROBADA: 'info', APLICADA: 'ok', RECHAZADA: 'neutro' }

export function estadoVisible(v: Pick<VersionDeParametro, 'estado' | 'vigenteDesde'>, ahora: Date): EstadoVisible {
  if (v.estado === 'PROPUESTA') return 'PENDIENTE'
  if (v.estado === 'RECHAZADA') return 'RECHAZADA'
  return Date.parse(v.vigenteDesde) <= ahora.getTime() ? 'APLICADA' : 'APROBADA'
}

export type PropuestaEnBandeja = { parametro: ParametroFinanciero; version: VersionDeParametro }

/**
 * Reparte las propuestas pendientes: las que puedo revisar (de otra persona) y las mías (esperan a otra persona).
 * Sin sujeto conocido no se adivina: nada es «mío» y el servidor sigue siendo quien decide (regla 95.6.1).
 */
export function repartirPropuestas(parametros: readonly ParametroFinanciero[], yo: string | null): { paraMi: PropuestaEnBandeja[]; mias: PropuestaEnBandeja[] } {
  const todas = parametros.flatMap((parametro) => parametro.propuestas.map((version) => ({ parametro, version })))
  const esMia = (p: PropuestaEnBandeja) => yo !== null && p.version.propuestoPor === yo
  return { paraMi: todas.filter((p) => !esMia(p)), mias: todas.filter(esMia) }
}

/** El motivo que acepta el contrato (EntradaRechazoVersionParametro): 10 a 500 caracteres útiles. */
export const motivoValido = (motivo: string): boolean => motivo.trim().length >= 10 && motivo.trim().length <= 500
