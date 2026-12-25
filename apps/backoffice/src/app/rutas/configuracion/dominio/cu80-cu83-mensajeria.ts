import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import type { EntradaPlantillaNueva } from 'clientes/angular/notificaciones/model/entradaPlantillaNueva'
import type { EntradaVersionDePlantilla } from 'clientes/angular/notificaciones/model/entradaVersionDePlantilla'
import type { EnvioEnLista } from 'clientes/angular/notificaciones/model/envioEnLista'
import type { EstadoDeLaMensajeria } from 'clientes/angular/notificaciones/model/estadoDeLaMensajeria'
import type { PlantillaEnLista } from 'clientes/angular/notificaciones/model/plantillaEnLista'
import type { VersionDePlantillaDetalle } from 'clientes/angular/notificaciones/model/versionDePlantillaDetalle'
import type { VersionPropuesta } from 'clientes/angular/notificaciones/model/versionPropuesta'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { CURSOR_DESCENDENTE, cargadorDeListado } from './listado'

export type { EntradaPlantillaNueva, EntradaVersionDePlantilla, EnvioEnLista, EstadoDeLaMensajeria, PlantillaEnLista, VersionDePlantillaDetalle, VersionPropuesta }

/**
 * CU-80 · `listarPlantillas` (`notificaciones.yaml`, `GET /notificaciones/plantillas`): una fila por versión, SIN asunto,
 * cuerpo ni botones. CU-83 · `listarEnvios` (`GET /notificaciones/envios`): auditoría de entrega SIN destinatario,
 * contenido ni identificador del proveedor (regla 90.2). Ambas exigen AUDITORIA_LEER y paginan (`antesDe`, `antesDeId`).
 */
export const cargarPlantillas = (http: HttpClient, gateway: string): CargadorDePagina<PlantillaEnLista> =>
  cargadorDeListado<PlantillaEnLista>(http, `${gateway}/notificaciones/plantillas`, CURSOR_DESCENDENTE)

export const cargarEnvios = (http: HttpClient, gateway: string): CargadorDePagina<EnvioEnLista> =>
  cargadorDeListado<EnvioEnLista>(http, `${gateway}/notificaciones/envios`, CURSOR_DESCENDENTE)

export const cargadorDePlantillas = (): CargadorDePagina<PlantillaEnLista> => cargarPlantillas(inject(HttpClient), inject(GATEWAY))
export const cargadorDeEnvios = (): CargadorDePagina<EnvioEnLista> => cargarEnvios(inject(HttpClient), inject(GATEWAY))

/** L11 · `consultarEstadoDeLaMensajeria` (`GET /notificaciones/estado`): despachador y estado real de cada canal. */
export const consultarEstado = (http: HttpClient, gateway: string): Promise<EstadoDeLaMensajeria> =>
  firstValueFrom(http.get<EstadoDeLaMensajeria>(`${gateway}/notificaciones/estado`))

/** L11 · `verVersionDePlantilla` (`GET /notificaciones/plantillas/versiones/{versionId}`): el texto que lee quien revisa. */
export const consultarVersion = (http: HttpClient, gateway: string, versionId: string): Promise<VersionDePlantillaDetalle> =>
  firstValueFrom(http.get<VersionDePlantillaDetalle>(`${gateway}/notificaciones/plantillas/versiones/${encodeURIComponent(versionId)}`))

/**
 * L11 · Escrituras de plantillas con cuatro ojos. Todas llevan `Idempotency-Key`: la gobierna el contenido
 * (`contextoIdempotente`), así un reintento del mismo envío reusa la clave y no propone dos veces.
 */
export const proponerPlantilla = (http: HttpClient, gateway: string, cuerpo: EntradaPlantillaNueva): Observable<VersionPropuesta> =>
  http.post<VersionPropuesta>(`${gateway}/notificaciones/plantillas`, cuerpo, { context: contextoIdempotente() })

export const proponerVersion = (http: HttpClient, gateway: string, plantillaId: string, cuerpo: EntradaVersionDePlantilla): Observable<VersionPropuesta> =>
  http.post<VersionPropuesta>(`${gateway}/notificaciones/plantillas/${encodeURIComponent(plantillaId)}/versiones`, cuerpo, { context: contextoIdempotente() })

export const aprobarVersion = (http: HttpClient, gateway: string, versionId: string): Observable<VersionDePlantillaDetalle> =>
  http.post<VersionDePlantillaDetalle>(`${gateway}/notificaciones/plantillas/versiones/${encodeURIComponent(versionId)}/aprobacion`, null, { context: contextoIdempotente() })

export const rechazarVersion = (http: HttpClient, gateway: string, versionId: string, motivo: string): Observable<VersionDePlantillaDetalle> =>
  http.post<VersionDePlantillaDetalle>(`${gateway}/notificaciones/plantillas/versiones/${encodeURIComponent(versionId)}/rechazo`, { motivo }, { context: contextoIdempotente() })

/** Las mismas operaciones atadas al `HttpClient` y al gateway del inyector (se llama en el contexto de inyección). */
export function operacionesDePlantillas() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    estado: () => consultarEstado(http, gateway),
    version: (versionId: string) => consultarVersion(http, gateway, versionId),
    proponerPlantilla: (cuerpo: EntradaPlantillaNueva) => proponerPlantilla(http, gateway, cuerpo),
    proponerVersion: (plantillaId: string, cuerpo: EntradaVersionDePlantilla) => proponerVersion(http, gateway, plantillaId, cuerpo),
    aprobar: (versionId: string) => aprobarVersion(http, gateway, versionId),
    rechazar: (versionId: string, motivo: string) => rechazarVersion(http, gateway, versionId, motivo),
  }
}
