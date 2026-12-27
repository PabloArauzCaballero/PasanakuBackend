import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import type { BandejaDeColasMuertas, MensajeSinProcesar, ResultadoDeReproceso } from 'clientes/angular/auditoria'
import { firstValueFrom } from 'rxjs'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'

/** Sistemas › Mensajes sin procesar (CU-191): lo que ningún consumidor pudo procesar. Nunca llega el cuerpo. */
export type FilaDeMensaje = {
  id: string
  topico: string
  motivo: string
  cayo: string
  cayoIso: string
  reprocesos: string
  evento: string
  estacionado: boolean
}

export function filaDeMensaje(m: MensajeSinProcesar): FilaDeMensaje {
  return {
    id: `${m.topico}:${m.particion}:${m.posicion}`,
    topico: m.topico,
    motivo: m.motivo,
    cayo: formatearFecha(m.cayo, false),
    cayoIso: m.cayo,
    reprocesos: m.reprocesos.toLocaleString('es-BO'),
    evento: m.eventoId ?? '—',
    estacionado: m.situacion === 'ESTACIONADO',
  }
}

export function recursoColasMuertas() {
  const gateway = inject(GATEWAY)
  return httpResource<BandejaDeColasMuertas>(() => `${gateway}/plataforma/colas-muertas`)
}

export type Rechazo = Pick<Partial<ErrorTraducido>, 'trazaId' | 'estado' | 'sinConexion'> & { mensaje: string; releer?: boolean }

export function rechazoDeReproceso(e: unknown): Rechazo {
  const t = (e ?? {}) as Partial<ErrorTraducido>
  const base = { trazaId: t.trazaId, estado: t.estado, sinConexion: t.sinConexion }
  if (t.codigo === 'AP-CU191-01') return { ...base, mensaje: 'No queda nada pendiente en esa cola: alguien ya la reprocesó.', releer: true }
  if (t.codigo === 'AP-CU191-02') return { ...base, mensaje: 'La cola de mensajes no responde. Probá de nuevo en unos minutos.' }
  if (t.estado === 403) return { ...base, mensaje: 'Podés ver la bandeja, pero no reprocesar. Pedí el permiso para gestionar incidentes.' }
  return { ...base, mensaje: typeof t.mensaje === 'string' ? t.mensaje : 'No se pudo reprocesar. Probá de nuevo.' }
}

export function reprocesoDeColas() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (topico: string, motivo: string) =>
    firstValueFrom(http.post<ResultadoDeReproceso>(`${gateway}/plataforma/colas-muertas/${encodeURIComponent(topico)}/reprocesos`, { motivo }, { context: contextoIdempotente(`cola:${topico}:${motivo}`) }))
}
