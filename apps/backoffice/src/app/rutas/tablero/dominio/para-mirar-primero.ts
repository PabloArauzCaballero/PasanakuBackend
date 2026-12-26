import type { Tarjeta } from './indicadores'

/** El color dice qué pasó, siempre con su palabra al lado: rojo lo que falta, amarillo lo que hay que explicar. */
export const TONO_DE_DIFERENCIA = { falta: 'error', sobra: 'aviso', negativo: 'error', cuadra: 'ok' } as const

const ORDEN = ['falta', 'negativo', 'sobra'] as const

/** Lo que no cierra, lo más grave arriba. «Cuadra» no va: no hay nada que hacer. */
export function clavesDe(tarjetas: readonly Tarjeta[]): Tarjeta[] {
  return ORDEN.flatMap((d) => tarjetas.filter((k) => k.estado === 'valor' && k.diferencia === d))
}

/** «2026-01» → «2025-12». El que sigue hacia atrás, para no dejar a nadie en un período vacío. */
export function periodoAnterior(periodo: string): string {
  const [anio, mes, dia] = periodo.split('-').map(Number)
  if (mes === undefined) return String(anio! - 1)
  const d = dia === undefined ? new Date(anio!, mes - 2, 1) : new Date(anio!, mes - 1, dia - 1)
  const dos = (n: number) => String(n).padStart(2, '0')
  const suMes = `${d.getFullYear()}-${dos(d.getMonth() + 1)}`
  return dia === undefined ? suMes : `${suMes}-${dos(d.getDate())}`
}
