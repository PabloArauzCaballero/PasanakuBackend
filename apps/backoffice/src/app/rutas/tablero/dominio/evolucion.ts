import type { PuntoDeEvolucion } from '@aportaya/ui/grafico-de-evolucion/grafico-de-evolucion'
import { type IndicadorPublicado, textoDelValor } from './indicadores'

/** Cómo se movió un indicador hasta el período pedido, y desde cuándo hay datos. */
export type Evolucion = {
  puntos: PuntoDeEvolucion[]
  /** El primer período con datos, en palabras. */
  desde?: string
  /** El mismo mes del año pasado, si se midió con la misma fórmula. */
  haceUnAnio?: string
}

/** Los que trae el servidor antes del período pedido (`periodosDeSerie`): doce, para llegar al mismo mes del año pasado. */
export const PERIODOS_ANTERIORES = 12

/** «octubre de 2026», «17 oct 2026» o «2026». El período es un texto sin zona: se lee en UTC para no correrlo un día. */
export function periodoEnPalabras(periodo: string): string {
  if (periodo.length === 4) return periodo
  const fecha = new Date(periodo.length === 7 ? `${periodo}-01T00:00:00Z` : `${periodo}T00:00:00Z`)
  const forma: Intl.DateTimeFormatOptions = periodo.length === 7 ? { month: 'long', year: 'numeric' } : { day: 'numeric', month: 'short', year: 'numeric' }
  return new Intl.DateTimeFormat('es', { ...forma, timeZone: 'UTC' }).format(fecha)
}

/** `cuantos` períodos antes, de la misma granularidad. */
export function periodoAnterior(periodo: string, cuantos = 1): string {
  const [anio, mes, dia] = periodo.split('-').map(Number) as [number, number?, number?]
  if (!mes) return String(anio - cuantos)
  if (!dia) return new Date(Date.UTC(anio, mes - 1 - cuantos, 1)).toISOString().slice(0, 7)
  return new Date(Date.UTC(anio, mes - 1, dia - cuantos)).toISOString().slice(0, 10)
}

export function evolucion(i: IndicadorPublicado, periodo: string): Evolucion {
  const medidos = new Map((i.serie ?? []).map((s) => [s.periodo, { valor: s.valor, version: s.definicionVersion }]))
  medidos.set(periodo, { valor: i.valor!, version: i.definicionVersion })
  // Empieza donde empiezan los datos: antes no hay huecos, todavía no se medía.
  const primero = [...medidos.keys()].sort()[0]!
  let version: string | undefined
  const puntos: PuntoDeEvolucion[] = []
  for (let atras = PERIODOS_ANTERIORES; atras >= 0; atras--) {
    const p = periodoAnterior(periodo, atras)
    if (p < primero) continue
    const m = medidos.get(p)
    if (!m) {
      puntos.push({ periodo: periodoEnPalabras(p), texto: 'Sin datos publicados' })
      continue
    }
    puntos.push({ periodo: periodoEnPalabras(p), valor: m.valor, texto: textoDelValor(m.valor, i.unidad), corte: version !== undefined && version !== m.version })
    version = m.version
  }
  const unAnioAntes = periodo.length === 7 ? medidos.get(periodoAnterior(periodo, 12)) : undefined
  return {
    puntos,
    desde: i.datosDesde ? periodoEnPalabras(i.datosDesde) : undefined,
    haceUnAnio: unAnioAntes?.version === i.definicionVersion && unAnioAntes ? textoDelValor(unAnioAntes.valor, i.unidad) : undefined,
  }
}

/** Con un solo valor no hay evolución que dibujar. */
export function seDibuja(e: Evolucion | undefined): boolean {
  return (e?.puntos.filter((p) => p.valor !== undefined).length ?? 0) > 1
}
