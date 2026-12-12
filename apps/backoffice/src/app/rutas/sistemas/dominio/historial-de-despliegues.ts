import type { Despliegue } from './puertos'

/** Bolivia has no daylight saving: a day is fixed at UTC-4, the same zone the server uses for its deadlines. */
const DESFASE_LA_PAZ_MS = -4 * 60 * 60 * 1000
const UN_DIA_MS = 24 * 60 * 60 * 1000

export type ResultadoEnGrafico = 'exitoso' | 'fallido' | 'cancelado'
export type BarraDelDia = { dia: string; exitosos: number; fallidos: number; cancelados: number; total: number }
export type FilaDeServicio = { servicio: string; barras: BarraDelDia[]; total: number }
export type PuntoEnElTiempo = { id: string; servicio: string; posicion: number; resultado: ResultadoEnGrafico; etiqueta: string }
export type HistorialDibujable = { dias: string[]; filas: FilaDeServicio[]; maximoPorDia: number; puntos: PuntoEnElTiempo[] }

/** The La Paz calendar day (YYYY-MM-DD) of an ISO instant. */
export function diaLocal(iso: string): string {
  return new Date(new Date(iso).getTime() + DESFASE_LA_PAZ_MS).toISOString().slice(0, 10)
}

function resultadoDe(d: Despliegue): ResultadoEnGrafico {
  return d.estado === 'exitoso' ? 'exitoso' : d.estado === 'cancelado' ? 'cancelado' : 'fallido'
}

/**
 * Turns the deployments of a window into what the Grafana-like view draws: one row per service with a stacked bar per
 * day (successful under, failed and cancelled over) and a timeline point per deployment, placed by its instant inside
 * the window. Pure; deployments without an instant (simulated source) are left out of the drawing, never invented.
 */
export function historialDibujable(despliegues: readonly Despliegue[], ventana: { desdeIso: string; hastaIso: string }): HistorialDibujable {
  const desde = new Date(ventana.desdeIso).getTime()
  const hasta = new Date(ventana.hastaIso).getTime()
  const dias: string[] = []
  for (let t = desde; diaLocal(new Date(t).toISOString()) <= diaLocal(ventana.hastaIso); t += UN_DIA_MS) dias.push(diaLocal(new Date(t).toISOString()))
  const conInstante = despliegues.filter((d) => d.terminadoIso)
  const servicios = [...new Set(conInstante.map((d) => d.servicio))].sort((a, b) => a.localeCompare(b, 'es'))
  const filas = servicios.map((servicio) => {
    const propios = conInstante.filter((d) => d.servicio === servicio)
    const barras = dias.map((dia) => {
      const delDia = propios.filter((d) => diaLocal(d.terminadoIso as string) === dia)
      const cuenta = (r: ResultadoEnGrafico) => delDia.filter((d) => resultadoDe(d) === r).length
      return { dia, exitosos: cuenta('exitoso'), fallidos: cuenta('fallido'), cancelados: cuenta('cancelado'), total: delDia.length }
    })
    return { servicio, barras, total: propios.length }
  })
  const maximoPorDia = Math.max(1, ...filas.flatMap((f) => f.barras.map((b) => b.total)))
  const ancho = Math.max(1, hasta - desde)
  const puntos = conInstante.map((d) => ({
    id: d.id,
    servicio: d.servicio,
    posicion: Math.min(1, Math.max(0, (new Date(d.terminadoIso as string).getTime() - desde) / ancho)),
    resultado: resultadoDe(d),
    etiqueta: `${d.servicio} · ${d.version} · ${d.desplegadoEl} · ${d.estado}`,
  }))
  return { dias, filas, maximoPorDia, puntos }
}
