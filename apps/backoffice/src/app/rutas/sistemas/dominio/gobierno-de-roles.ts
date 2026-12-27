import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/**
 * Gobierno de roles personalizados (GU-16, CU-135) y de cuentas de servicio (GU-18, CU-136). Los tipos son los de
 * `identidad.yaml`; cada acto lleva la `evidenciaMfa` que entrega `ap-dialogo-de-acto` y su motivo. La credencial de
 * una cuenta de servicio solo existe en la respuesta de la rotación: este módulo no la guarda en ninguna parte.
 */
export type EstadoDeCambioDeRol = 'APLICADO' | 'PENDIENTE_DE_APROBACION' | 'RECHAZADA'
export type SalidaDeRol = { estado: EstadoDeCambioDeRol; rolId?: string | null; solicitudId?: string | null }
export type EntradaDeCreacionDeRol = { codigo: string; nombre: string; descripcion?: string | null; permisos: string[]; motivo: string; evidenciaMfa: string }
export type EntradaDeEdicionDeRol = { nombre: string; descripcion?: string | null; permisos: string[]; motivo: string; evidenciaMfa: string }
export type EntradaConMotivo = { motivo: string; evidenciaMfa: string }
export type SolicitudDeRol = {
  id: string
  tipo: 'CREAR' | 'EDITAR' | 'RETIRAR' | 'ASIGNAR'
  /** En `ASIGNAR`, quién recibiría el rol y hasta cuándo. */
  usuarioId?: string | null
  vigenteHasta?: string | null
  rolId?: string | null
  codigo: string
  nombre: string
  descripcion?: string | null
  permisos: string[]
  motivo: string
  propuestaPor: string
  /** Vacío si esa persona ya no es personal activo. */
  propuestaPorNombre?: string | null
  propuestaEn: string
  /** Pasada esta hora no se puede aprobar: se pide de nuevo. */
  venceEn: string
  /** Quiénes pasarían a tener los permisos. Si la lista cambia, el servidor rechaza la aprobación (AP-CU135-15). */
  recibirian: { usuarioId: string; nombre?: string | null }[]
  /** Los de riesgo alto o crítico que esas personas pasarían a tener. */
  permisosDeRiesgo: string[]
}

export type CuentaDeServicio = {
  id: string
  usuarioId: string
  rolCodigo: string
  nombre: string
  estado: 'ACTIVA' | 'REVOCADA'
  venceEn: string
  creadaEn: string
  credencialRotadaEn: string
  revocadaEn?: string | null
}
/** A user carrying a live SERVICIO_* role with no governed account yet (`GET /cuentas-servicio/candidatas`, identidad 2.4.0). */
export type CandidataACuentaDeServicio = { usuarioId: string; codigoPublico: string; rolCodigo: string }
export type EntradaDeAltaDeCuentaDeServicio = { usuarioId: string; nombre: string; venceEn: string; motivo: string; evidenciaMfa: string }
export type SalidaDeAltaDeCuentaDeServicio = { cuentaId: string; usuarioId: string; rolCodigo: string; venceEn: string }
export type EntradaDeRotacion = { venceEn?: string | null; motivo: string; evidenciaMfa: string }
export type SalidaDeRotacion = { cuentaId: string; credencial: string; venceEn: string; sesionesCerradas: number }
export type SalidaDeRevocacion = { cuentaId: string; asignacionesRevocadas: number; sesionesCerradas: number }

/** Los niveles del catálogo que obligan a cuatro ojos (`permiso.nivel_riesgo`; A1 del plan del lote F). */
export const RIESGO_DE_CUATRO_OJOS: readonly string[] = ['ALTO', 'CRITICO']

/** Qué pasa al guardar un rol, dicho antes de confirmar. Quitar un permiso cierra las sesiones de quienes tienen el rol (CU-135). */
export function efectoDeGuardarRol(deRiesgo: boolean, quitaPermisos: boolean): string {
  const cuando = deRiesgo
    ? 'Incluye permisos de riesgo alto o crítico: no se aplica ahora, queda pendiente hasta que otra persona lo apruebe.'
    : 'El cambio se aplica al confirmar y queda en la auditoría.'
  if (!quitaPermisos) return cuando
  return `${cuando} Le quita permisos al rol: cuando se aplica, se cierran las sesiones de quienes lo tienen y tienen que volver a entrar. En general es inmediato; si hay un problema en la plataforma puede tardar hasta 15 minutos.`
}

export function solicitudesDeRol() {
  const gateway = inject(GATEWAY)
  return httpResource<SolicitudDeRol[]>(() => `${gateway}/roles/solicitudes`)
}

export function cuentasDeServicio() {
  const gateway = inject(GATEWAY)
  return httpResource<CuentaDeServicio[]>(() => `${gateway}/cuentas-servicio`)
}

export function candidatasACuentaDeServicio() {
  const gateway = inject(GATEWAY)
  return httpResource<CandidataACuentaDeServicio[]>(() => `${gateway}/cuentas-servicio/candidatas`)
}

/** Los actos con servicio propio, listos para inyectar en un componente. */
export function accionesDeRoles() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const post = <S>(ruta: string, cuerpo: object): Observable<S> => http.post<S>(`${gateway}${ruta}`, cuerpo, { context: contextoIdempotente() })
  return {
    crear: (entrada: EntradaDeCreacionDeRol) => post<SalidaDeRol>('/roles', entrada),
    editar: (rolId: string, entrada: EntradaDeEdicionDeRol) =>
      http.patch<SalidaDeRol>(`${gateway}/roles/${rolId}`, entrada, { context: contextoIdempotente() }),
    retirar: (rolId: string, entrada: EntradaConMotivo) => post<SalidaDeRol>(`/roles/${rolId}/retiro`, entrada),
    aprobar: (solicitudId: string, entrada: EntradaConMotivo) => post<SalidaDeRol>(`/roles/solicitudes/${solicitudId}/aprobacion`, entrada),
    rechazar: (solicitudId: string, entrada: EntradaConMotivo) => post<SalidaDeRol>(`/roles/solicitudes/${solicitudId}/rechazo`, entrada),
  }
}

export function accionesDeCuentasDeServicio() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const post = <S>(ruta: string, cuerpo: object): Observable<S> => http.post<S>(`${gateway}${ruta}`, cuerpo, { context: contextoIdempotente() })
  return {
    registrar: (entrada: EntradaDeAltaDeCuentaDeServicio) => post<SalidaDeAltaDeCuentaDeServicio>('/cuentas-servicio', entrada),
    rotar: (cuentaId: string, entrada: EntradaDeRotacion) => post<SalidaDeRotacion>(`/cuentas-servicio/${cuentaId}/rotacion`, entrada),
    revocar: (cuentaId: string, entrada: EntradaConMotivo) => post<SalidaDeRevocacion>(`/cuentas-servicio/${cuentaId}/revocacion`, entrada),
  }
}
