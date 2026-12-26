import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { DerechoAtendido } from 'clientes/angular/auditoria/model/derechoAtendido'
import type { DetalleDeDerecho } from 'clientes/angular/auditoria/model/detalleDeDerecho'
import type { EntradaBorradoDeDatos } from 'clientes/angular/auditoria/model/entradaBorradoDeDatos'
import type { EntradaRespuestaDeDerecho } from 'clientes/angular/auditoria/model/entradaRespuestaDeDerecho'
import type { FilaDeDerecho } from 'clientes/angular/auditoria/model/filaDeDerecho'
import type { Tono } from '@aportaya/ui/tono/tono'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import { cargadorPorCursor } from '../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { pedirPagina, type FormaDePagina } from './paginas'
import { textosDerechos } from '../derechos/textos'

export type { DerechoAtendido, DetalleDeDerecho, EntradaBorradoDeDatos, EntradaRespuestaDeDerecho, FilaDeDerecho }

const FORMA: FormaDePagina = { parametroFecha: 'despuesDe', parametroId: 'despuesDeId', campoFecha: 'proximoDespuesDe', campoId: 'proximoDespuesDeId', multiplesConComa: false }

/** CU-07 · la cola (`listarDerechos`), por vencimiento. */
export function cargadorDeDerechos(): CargadorDePagina<FilaDeDerecho> {
  return cargadorPorCursor(pedirPagina<FilaDeDerecho>(inject(HttpClient), `${inject(GATEWAY)}/auditoria/derechos`, FORMA, ['abiertas']))
}

/** CU-07 · lo que se hace con un pedido. Se crea en un contexto de inyección. */
export function crearAtencionDeDerechos() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const opciones = () => ({ context: contextoIdempotente() })
  return {
    abrir: (id: string) => http.get<DetalleDeDerecho>(`${gateway}/auditoria/derechos/${encodeURIComponent(id)}`),
    responder: (id: string, cuerpo: EntradaRespuestaDeDerecho) => http.post<DerechoAtendido>(`${gateway}/auditoria/derechos/${encodeURIComponent(id)}/respuesta`, cuerpo, opciones()),
    proponer: (id: string, cuerpo: EntradaBorradoDeDatos) => http.post<DerechoAtendido>(`${gateway}/auditoria/derechos/${encodeURIComponent(id)}/borrado`, cuerpo, opciones()),
    confirmar: (id: string) => http.post<DerechoAtendido>(`${gateway}/auditoria/derechos/${encodeURIComponent(id)}/borrado/confirmacion`, null, opciones()),
    descartar: (id: string) => http.post<DerechoAtendido>(`${gateway}/auditoria/derechos/${encodeURIComponent(id)}/borrado/descarte`, null, opciones()),
  }
}

export const estaAbierta = (estado: string): boolean => estado === 'RECIBIDA' || estado === 'EN_PROCESO'
const TONOS: Readonly<Record<string, Tono>> = { RECIBIDA: 'aviso', EN_PROCESO: 'info', ATENDIDA: 'ok', PARCIAL: 'ok', RECHAZADA: 'neutro' }

/** El estado como lo lee quien atiende: primero lo que tiene que hacer. */
export function situacion(d: { estado: string; borradoAprobado: boolean; vence: string; esperaConfirmacion?: boolean }, ahora: string): { texto: string; tono: Tono } {
  if (estaAbierta(d.estado) && Date.parse(d.vence) < Date.parse(ahora)) return { texto: textosDerechos.vencida, tono: 'error' }
  if (estaAbierta(d.estado) && d.borradoAprobado) return { texto: textosDerechos.aprobado, tono: 'info' }
  if (d.esperaConfirmacion) return { texto: textosDerechos.esperaFirma, tono: 'aviso' }
  return { texto: textosDerechos.estados[d.estado] ?? d.estado, tono: TONOS[d.estado] ?? 'neutro' }
}

/** `transaccion_billetera (Norma)` se lee «Transaccion billetera (Norma)»: la norma queda tal cual. */
export function conNombreLegible(retenido: string): string {
  const corte = retenido.indexOf(' (')
  const nombre = (corte < 0 ? retenido : retenido.slice(0, corte)).replaceAll('_', ' ')
  return nombre.charAt(0).toUpperCase() + nombre.slice(1) + (corte < 0 ? '' : retenido.slice(corte))
}

const entre = (texto: string, minimo: number, maximo: number) => texto.trim().length >= minimo && texto.trim().length <= maximo
export type ErroresDeRespuesta = { resultado?: string; respuesta?: string }
export type ErroresDeBorrado = { fecha?: string; motivo?: string }

/** Lo mismo que exige el contrato, dicho campo por campo. */
export function validarRespuesta(resultado: string | null, respuesta: string): ErroresDeRespuesta {
  const e = textosDerechos.errores
  return { ...(resultado ? {} : { resultado: e.resultado }), ...(entre(respuesta, 20, 2000) ? {} : { respuesta: e.respuesta }) }
}
export function validarBorrado(fecha: string, motivo: string, hoy: string): ErroresDeBorrado {
  const e = textosDerechos.errores
  return { ...(/^\d{4}-\d{2}-\d{2}$/.test(fecha) && fecha <= hoy ? {} : { fecha: e.fecha }), ...(entre(motivo, 10, 500) ? {} : { motivo: e.motivo }) }
}
