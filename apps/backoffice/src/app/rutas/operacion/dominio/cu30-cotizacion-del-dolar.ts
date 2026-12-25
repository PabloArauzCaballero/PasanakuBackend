import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { OperacionesSinCotizacion } from 'clientes/angular/cumplimiento/model/operacionesSinCotizacion'
import type { CotizacionManual } from 'clientes/angular/tarifas/model/cotizacionManual'
import type { CotizacionesDelDolar } from 'clientes/angular/tarifas/model/cotizacionesDelDolar'
import type { EntradaAutorizacionCotizacionManual } from 'clientes/angular/tarifas/model/entradaAutorizacionCotizacionManual'
import type { EntradaCotizacionManual } from 'clientes/angular/tarifas/model/entradaCotizacionManual'
import type { EntradaRechazoCotizacionManual } from 'clientes/angular/tarifas/model/entradaRechazoCotizacionManual'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

export type { OperacionesSinCotizacion, CotizacionManual, CotizacionesDelDolar, EntradaCotizacionManual }

/** Condición 102 · las operaciones de tarifas para la cotización del dólar. Se crea en un contexto de inyección. */
export function crearCotizacionesDelDolar() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    /** Cuántas operaciones esperan una cotización y de qué días: solo números, de cumplimiento. */
    sinMedir: () => http.get<OperacionesSinCotizacion>(`${gateway}/uif/operaciones/sin-cotizacion`),
    cargar: () => http.get<CotizacionesDelDolar>(`${gateway}/tarifas/cotizaciones-del-dolar`),
    pedir: (cuerpo: EntradaCotizacionManual) => http.post<CotizacionManual>(`${gateway}/tarifas/cotizaciones-del-dolar`, cuerpo, { context: contextoIdempotente() }),
    autorizar: (id: string, motivo?: string) => http.post<CotizacionManual>(`${gateway}/tarifas/cotizaciones-del-dolar/${encodeURIComponent(id)}/autorizacion`, (motivo ? { motivo } : {}) satisfies EntradaAutorizacionCotizacionManual, { context: contextoIdempotente() }),
    rechazar: (id: string, motivo: string) => http.post<CotizacionManual>(`${gateway}/tarifas/cotizaciones-del-dolar/${encodeURIComponent(id)}/rechazo`, { motivo } satisfies EntradaRechazoCotizacionManual, { context: contextoIdempotente() }),
  }
}

export type CampoDelPedido = Exclude<keyof EntradaCotizacionManual, 'corrige'>
export type ErroresDelPedido = Partial<Record<CampoDelPedido, string>>
export const PEDIDO_VACIO: EntradaCotizacionManual = { fecha: '', bolivianosPorDolar: '', fuenteNombre: '', fuenteUrl: '' }

/** Lo mismo que exige el contrato, dicho campo por campo. Acepta la coma decimal que se escribe acá. */
export function normalizar(p: EntradaCotizacionManual): EntradaCotizacionManual {
  return { fecha: p.fecha, bolivianosPorDolar: p.bolivianosPorDolar.trim().replace(',', '.'), fuenteNombre: p.fuenteNombre.trim(), fuenteUrl: p.fuenteUrl.trim() }
}

export function validarPedido(p: EntradaCotizacionManual, t: Record<CampoDelPedido, string>): ErroresDelPedido {
  const errores: ErroresDelPedido = {}
  if (!/^\d{4}-\d{2}-\d{2}$/.test(p.fecha)) errores.fecha = t.fecha
  if (!/^(?=.*[1-9])\d{1,4}(\.\d{1,6})?$/.test(p.bolivianosPorDolar)) errores.bolivianosPorDolar = t.bolivianosPorDolar
  if (p.fuenteNombre.length < 3 || p.fuenteNombre.length > 120) errores.fuenteNombre = t.fuenteNombre
  if (!/^https:\/\/\S+$/.test(p.fuenteUrl) || p.fuenteUrl.length > 500) errores.fuenteUrl = t.fuenteUrl
  return errores
}

/** `-90.00` se lee «90 % por debajo»; con la dirección escrita no depende del signo ni del color. */
export function desvioLegible(porciento: string): string {
  const valor = legible(porciento.replace('-', '')).replace(/,00$/, '')
  return `${valor} % por ${porciento.startsWith('-') ? 'debajo' : 'encima'}`
}

/** Un motivo sirve si explica algo: lo mismo que exige el contrato. */
export const motivoValido = (motivo: string): boolean => motivo.trim().length >= 10 && motivo.trim().length <= 500

/** Sin los ceros que solo rellenan la precisión de la base: `6.970000` se lee 6,97. */
export function legible(valor: string): string {
  const [entero, decimales = ''] = valor.split('.')
  return `${entero},${decimales.replace(/0+$/, '').padEnd(2, '0')}`
}
