import type { EntradaCierreDeOrden, OrdenSinRespuesta } from './cu122-sin-respuesta'
import { textosSinRespuesta } from '../textos'

const F = textosSinRespuesta.falta
const SEIS = /^\d{1,12}\.\d{6}$/

/** Lo que se escribe en el diálogo, siempre como texto: las cuotas no pasan por `number`. */
export type DatosDeCierre = {
  desenlace: string
  comprobante: string
  motivo: string
  transaccion: string
  posicionExterna: string
  constitucion: string
  vencimiento: string
  cuotas: string
  valorCuota: string
}
export type CampoDeCierre = keyof DatosDeCierre
export const CIERRE_VACIO: DatosDeCierre = { desenlace: '', comprobante: '', motivo: '', transaccion: '', posicionExterna: '', constitucion: '', vencimiento: '', cuotas: '', valorCuota: '' }

/** Qué falta, campo por campo. Los datos de la inversión solo se piden si el aliado dice que se hizo. */
export function erroresDeCierre(d: DatosDeCierre, tipo: string): Partial<Record<CampoDeCierre, string>> {
  const e: Partial<Record<CampoDeCierre, string>> = {}
  if (!d.desenlace) e.desenlace = F.desenlace
  if (d.comprobante.trim().length < 4) e.comprobante = F.comprobante
  if (d.motivo.trim().length < 20) e.motivo = F.motivo
  if (d.desenlace !== 'CONFIRMADA') return e
  for (const c of ['transaccion', 'posicionExterna', 'constitucion'] as const) if (!d[c].trim()) e[c] = F.dato
  if (tipo === 'DPF') {
    if (!d.vencimiento) e.vencimiento = F.dato
    else if (d.constitucion && d.vencimiento <= d.constitucion) e.vencimiento = F.vencimiento
  } else {
    for (const c of ['cuotas', 'valorCuota'] as const) if (!SEIS.test(d[c].trim())) e[c] = F.seisDecimales
  }
  return e
}

/** El importe es el de la orden: no se escribe, y el servidor exige que coincida. */
export function cuerpoDeCierre(d: DatosDeCierre, orden: OrdenSinRespuesta): EntradaCierreDeOrden {
  const base = { desenlace: d.desenlace as EntradaCierreDeOrden['desenlace'], comprobante: d.comprobante.trim(), motivo: d.motivo.trim() }
  if (d.desenlace !== 'CONFIRMADA') return base
  const propios = orden.tipoDeProducto === 'DPF' ? { vencimiento: d.vencimiento } : { cuotas: d.cuotas.trim(), valorCuota: d.valorCuota.trim() }
  return { ...base, confirmacion: { transaccion: d.transaccion.trim(), posicionExterna: d.posicionExterna.trim(), monto: orden.monto, constitucion: d.constitucion, ...propios } }
}
