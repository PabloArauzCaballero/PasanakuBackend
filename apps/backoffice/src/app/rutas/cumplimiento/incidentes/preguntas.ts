import type { AvisoALosAfectados } from 'clientes/angular/cumplimiento'
import type { Observable } from 'rxjs'
import type { crearAvisoALosAfectados } from './dominio/afectados'
import { textosDeIncidente as T } from './textos'

export type Pregunta = 'confirmar' | 'descartar' | 'cerrar' | 'noCerrar' | 'bajar' | 'noBajar'
export const descarta = (p: Pregunta | null) => p === 'descartar' || p === 'noCerrar' || p === 'noBajar'
const pedida = (a?: AvisoALosAfectados) => a?.estimaciones.find((e) => e.estado === 'PEDIDA')

/** Lo que se pregunta antes de cada decisión: qué va a pasar y si se puede deshacer. */
export function textoDeLaPregunta(p: Pregunta | null, a?: AvisoALosAfectados): { titulo: string; descripcion: string; accion: string } {
  switch (p) {
    case 'descartar': return { titulo: T.lista.preguntaDescartar, descripcion: T.lista.consecuenciaDescartar, accion: T.lista.descartar }
    case 'cerrar': return { titulo: T.cierre.pregunta, descripcion: T.cierre.consecuencia, accion: T.cierre.confirmar }
    case 'noCerrar': return { titulo: T.cierre.preguntaDescartar, descripcion: T.cierre.consecuenciaDescartar, accion: T.cierre.descartar }
    case 'bajar': return { titulo: T.estimacion.pregunta(pedida(a)?.cantidad ?? 0), descripcion: T.estimacion.consecuencia, accion: T.estimacion.confirmar }
    case 'noBajar': return { titulo: T.estimacion.preguntaDescartar, descripcion: T.estimacion.consecuenciaDescartar, accion: T.estimacion.descartar }
    default: return { titulo: T.lista.preguntaConfirmar(a?.listaPorConfirmar?.cantidad ?? 0), descripcion: T.lista.consecuenciaConfirmar, accion: T.lista.confirmar }
  }
}

/** El pedido de cada decisión y lo que se dice si salió. */
export function decision(p: Pregunta, a: AvisoALosAfectados, api: ReturnType<typeof crearAvisoALosAfectados>): [Observable<unknown>, string] {
  const id = a.incidenteId
  const lista = a.listaPorConfirmar?.listaId ?? ''
  const cierre = a.cierre?.cierreId ?? ''
  const baja = pedida(a)?.estimacionId ?? ''
  switch (p) {
    case 'confirmar': return [api.resolver(id, lista, 'CONFIRMAR'), T.lista.confirmada]
    case 'descartar': return [api.resolver(id, lista, 'DESCARTAR'), T.lista.descartada]
    case 'cerrar': return [api.resolverCierre(id, cierre, 'CONFIRMAR'), T.cierre.hecho]
    case 'noCerrar': return [api.resolverCierre(id, cierre, 'DESCARTAR'), T.cierre.descartado]
    case 'bajar': return [api.resolverEstimacion(id, baja, 'CONFIRMAR'), T.estimacion.confirmada]
    case 'noBajar': return [api.resolverEstimacion(id, baja, 'DESCARTAR'), T.estimacion.descartada]
  }
}
