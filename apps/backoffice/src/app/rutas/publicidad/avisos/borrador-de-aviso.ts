import type { Aviso, EntradaDeAviso } from '../dominio/cu180-avisos'
import { aInstante, textosAvisos } from './textos-de-avisos'

export const OBJETIVOS = [
  { valor: 'INFORMAR', texto: textosAvisos.objetivos.INFORMAR, detalle: 'Contamos cuántas personas lo tocan.' },
  { valor: 'PAGAR_APORTE', texto: textosAvisos.objetivos.PAGAR_APORTE, detalle: 'Contamos también cuántas pagan un aporte dentro de los 3 días de tocarlo.' },
]
export const CUANDOS = [
  { valor: 'YA', texto: 'Apenas lo aprueben', detalle: 'Si es horario de descanso, espera a que termine.' },
  { valor: 'FECHA', texto: 'Un día y una hora', detalle: 'Si para entonces no está aprobado, sale cuando lo aprueben.' },
]

export type Borrador = { nombre: string; titulo: string; cuerpo: string; ruta: string; publico: string | null; objetivo: string | null; cuando: string | null; dia: string; hora: string }

const entra = (v: string, maximo: number) => v.length > 0 && v.length <= maximo

/** El borrador como lo pide el contrato, o `null` si falta algo. Los saltos de línea del mensaje pasan a espacios. */
export function armarEntrada(b: Borrador): EntradaDeAviso | null {
  const [nombre, titulo, cuerpo] = [b.nombre.trim(), b.titulo.trim(), b.cuerpo.replace(/\s+/g, ' ').trim()]
  if (!entra(nombre, 80) || !entra(titulo, 50) || !entra(cuerpo, 150) || !b.ruta || !b.publico || !b.objetivo) return null
  const base = { nombre, titulo, cuerpo, ruta: b.ruta, publico: b.publico as Aviso['publico'], objetivo: b.objetivo as Aviso['objetivo'] }
  if (b.cuando === 'YA') return base
  return b.dia && b.hora ? { ...base, programadaPara: aInstante(b.dia, b.hora) } : null
}

export const FALTA = 'Falta completar esto.'
export const letrasUsadas = (v: string, maximo: number) => `${v.trim().length} de ${maximo} letras.`
/** Pasarse de largo se dice mientras se escribe; que falte, recién al intentar guardar. */
export function errorDeLargo(v: string, maximo: number, intento: boolean): string | undefined {
  const usadas = v.trim().length
  if (usadas > maximo) return `Es muy largo: entran ${maximo} letras y tiene ${usadas}.`
  return intento && !usadas ? FALTA : undefined
}
