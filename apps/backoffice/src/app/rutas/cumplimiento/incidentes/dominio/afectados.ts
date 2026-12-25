import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { AvisoALosAfectados, AvisoPorOtroMedio, EntradaDeAfectados, ListaDeAfectados, PaginaDeAfectados } from 'clientes/angular/cumplimiento'
import { GATEWAY } from '../../../../nucleo/gateway'
import { textosDeIncidente } from '../textos'

/** El máximo de `EntradaDeAfectados.usuarioIds` en `cumplimiento.yaml`. */
export const MAXIMO = 2000
export type SituacionDePersona = 'POR_CONFIRMAR' | 'SIN_ENTREGAR' | 'POR_OTRO_MEDIO'

/** CU-55 · las operaciones del aviso a los afectados. La clave de idempotencia la pone el interceptor. */
export function crearAvisoALosAfectados() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const base = (id: string) => `${gateway}/cumplimiento/seguridad/incidentes/${encodeURIComponent(id)}`
  return {
    consultar: (id: string): Observable<AvisoALosAfectados> => http.get<AvisoALosAfectados>(`${base(id)}/afectados`),
    cargar: (id: string, lista: EntradaDeAfectados): Observable<ListaDeAfectados> => http.post<ListaDeAfectados>(`${base(id)}/afectados`, lista),
    porOtroMedio: (id: string, persona: string, aviso: AvisoPorOtroMedio): Observable<unknown> =>
      http.post(`${base(id)}/afectados/personas/${encodeURIComponent(persona)}/aviso-por-otro-medio`, aviso),
    resolver: (id: string, listaId: string, decision: 'CONFIRMAR' | 'DESCARTAR'): Observable<unknown> =>
      http.post(`${base(id)}/afectados/${encodeURIComponent(listaId)}/resolucion`, { decision }),
    pedirCierre: (id: string, motivo: string): Observable<unknown> => http.post(`${base(id)}/afectados/cierre`, { motivo }),
    estimar: (id: string, cantidad: number, motivo: string): Observable<unknown> => http.post(`${base(id)}/afectados/estimacion`, { cantidad, motivo }),
    resolverEstimacion: (id: string, estimacionId: string, decision: 'CONFIRMAR' | 'DESCARTAR'): Observable<unknown> =>
      http.post(`${base(id)}/afectados/estimacion/${encodeURIComponent(estimacionId)}/resolucion`, { decision }),
    resolverCierre: (id: string, cierreId: string, decision: 'CONFIRMAR' | 'DESCARTAR'): Observable<unknown> =>
      http.post(`${base(id)}/afectados/cierre/${encodeURIComponent(cierreId)}/resolucion`, { decision }),
    personas: (id: string, situacion: SituacionDePersona, despuesDe?: string): Observable<PaginaDeAfectados> =>
      http.get<PaginaDeAfectados>(`${base(id)}/afectados/personas`, { params: { situacion, limite: 25, ...(despuesDe ? { despuesDe } : {}) } }),
  }
}

const IDENTIFICADOR = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/
const T = textosDeIncidente.carga
const primeros = (renglones: number[]) => renglones.slice(0, 5).join(', ') + (renglones.length > 5 ? '…' : '')

/** Lo que se pegó, un identificador por renglón. El error dice el renglón y nunca repite lo escrito: puede ser un nombre. */
export function leerIdentificadores(texto: string): { ids: string[]; error?: string } {
  const renglones = texto.split('\n').map((r, i) => ({ n: i + 1, valor: r.trim().toLowerCase() })).filter((r) => r.valor !== '')
  if (renglones.length === 0) return { ids: [], error: T.vacia }
  const ilegibles = renglones.filter((r) => !IDENTIFICADOR.test(r.valor))
  if (ilegibles.length > 0) return { ids: [], error: T.ilegible(primeros(ilegibles.map((r) => r.n))) }
  const vistos = new Set<string>()
  const repetidos = renglones.filter((r) => vistos.has(r.valor) || !vistos.add(r.valor))
  if (repetidos.length > 0) return { ids: [], error: T.repetida(primeros(repetidos.map((r) => r.n))) }
  if (vistos.size > MAXIMO) return { ids: [], error: T.demasiados(vistos.size) }
  return { ids: [...vistos] }
}
