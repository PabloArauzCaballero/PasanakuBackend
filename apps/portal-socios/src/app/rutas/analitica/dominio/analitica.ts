import type { AnaliticaDelSocio } from 'clientes/angular/publicidad'
import type { NombreDeIcono } from '@aportaya/ui/icono/icono'
import { formatearConteo } from '../../../nucleo/formatear-conteo'
import type { Plano } from '../../../nucleo/plano'

export type Analitica = Plano<AnaliticaDelSocio>
export type Semana = Analitica['tendencia'][number]
export type Termino = Analitica['terminosFrecuentes'][number]

/** Una fila de un gráfico de barras: siempre con texto e ícono; el color (`tinta`) nunca va solo (95.4.6). */
export type Barra = { clave: string; etiqueta: string; valor: number; porcentaje: number; tinta: 'ok' | 'neutro' | 'err' | 'marca'; icono?: NombreDeIcono }

/**
 * Porcentajes enteros que suman exactamente 100 (mayor resto): «41 · 12 · 7» → «68 · 20 · 12», nunca «68 · 20 · 11».
 * Son conteos, no dinero; igual se evita que el tablero muestre un total que no cierra.
 */
export function porcentajes(valores: readonly number[]): number[] {
  const total = valores.reduce((a, b) => a + b, 0)
  if (!total) return valores.map(() => 0)
  const exactos = valores.map((v) => (v * 100) / total)
  const base = exactos.map(Math.floor)
  let falta = 100 - base.reduce((a, b) => a + b, 0)
  const porResto = exactos.map((e, i) => ({ i, resto: e - Math.floor(e) })).sort((a, b) => b.resto - a.resto || a.i - b.i)
  for (const { i } of porResto) if (falta-- > 0) base[i]! += 1
  return base
}

/** «4.3» → «4,3»; sin dato → «—». El promedio llega como cadena decimal del contrato y no se recalcula. */
export const decimal = (v: string | null | undefined): string => (v ? v.replace('.', ',') : '—')

/** «4,3 de 5»; sin promedio, «Sin calificaciones» (nunca «— de 5», R0-637 H7). */
export const deCinco = (v: string | null | undefined): string => (v ? `${decimal(v)} de 5` : 'Sin calificaciones')

/** Conteos con separador de miles del país (es-BO): «123.456.789». No es dinero: el dinero va con `ap-monto`. */
export const entero = formatearConteo

export function barrasDeSentimiento(a: Analitica): Barra[] {
  const s = a.sentimiento
  const [p, n, m] = porcentajes([s.positivas, s.neutras, s.negativas])
  return [
    { clave: 'positivas', etiqueta: 'Positivas', valor: s.positivas, porcentaje: p!, tinta: 'ok', icono: 'aprobar' },
    { clave: 'neutras', etiqueta: 'Neutras', valor: s.neutras, porcentaje: n!, tinta: 'neutro', icono: 'menos' },
    { clave: 'negativas', etiqueta: 'Negativas', valor: s.negativas, porcentaje: m!, tinta: 'err', icono: 'rechazar' },
  ]
}

export function barrasDeEstrellas(d: Analitica['calificacionSocio']['distribucion']): Barra[] {
  const claves = ['5', '4', '3', '2', '1'] as const
  const valores = claves.map((k) => d[k] ?? 0)
  const pct = porcentajes(valores)
  return claves.map((k, i) => ({ clave: k, etiqueta: `${k} ${k === '1' ? 'estrella' : 'estrellas'}`, valor: valores[i]!, porcentaje: pct[i]!, tinta: 'marca', icono: 'estrella' }))
}

export function barrasDeTerminos(terminos: readonly Termino[], polaridad: Termino['polaridad']): Barra[] {
  const propios = terminos.filter((t) => t.polaridad === polaridad).sort((a, b) => b.menciones - a.menciones)
  const tope = Math.max(1, ...propios.map((t) => t.menciones))
  return propios.map((t) => ({ clave: t.termino, etiqueta: t.termino, valor: t.menciones, porcentaje: Math.round((t.menciones * 100) / tope), tinta: polaridad === 'POSITIVA' ? 'ok' : 'err', icono: polaridad === 'POSITIVA' ? 'aprobar' : 'advertencia' }))
}

/** El período del tablero: hasta hoy (UTC) y desde N días antes. El contrato admite hasta 366 días. */
export const PERIODOS = [
  { valor: '30', texto: '30 días' },
  { valor: '90', texto: '90 días' },
  { valor: '365', texto: '12 meses' },
]

export function rangoDe(dias: number, hoy = new Date()): { desde: string; hasta: string } {
  const hasta = new Date(Date.UTC(hoy.getUTCFullYear(), hoy.getUTCMonth(), hoy.getUTCDate()))
  const desde = new Date(hasta.getTime() - dias * 86_400_000)
  return { desde: desde.toISOString().slice(0, 10), hasta: hasta.toISOString().slice(0, 10) }
}

const FECHA_CORTA = new Intl.DateTimeFormat('es-BO', { day: 'numeric', month: 'short', timeZone: 'UTC' })
/** «2026-10-19» → «19 oct.» (la semana empieza ese lunes). */
export const semanaCorta = (iso: string): string => FECHA_CORTA.format(new Date(`${iso}T00:00:00Z`))

/** ¿No hay nada que mostrar en el período? Sin reseñas, sin sugerencias y sin ventas confirmadas. */
export const sinActividad = (a: Analitica): boolean =>
  a.calificacionSocio.cantidad === 0 && a.calificacionProductos.cantidad === 0 && a.sugerencias.recibidas === 0 && a.ventasConfirmadas === 0
