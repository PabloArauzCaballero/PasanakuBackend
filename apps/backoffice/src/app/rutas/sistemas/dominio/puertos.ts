import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import type { OperacionDeProveedores } from 'clientes/angular/notificaciones/model/operacionDeProveedores'
import { InjectionToken } from '@angular/core'

/**
 * Un puerto por pantalla de `sistemas/` (H2.S1.M1 / H4.S1.M1). Cada pantalla inyecta
 * su puerto — nunca importa datos directamente — y lo resuelve con `resource()`. Quién
 * implementa el puerto lo decide `proveedor-fuentes.ts`: la fuente simulada
 * (`@aportaya/simulado/backoffice-sistemas`, solo en desarrollo o demo) o la fuente no
 * disponible (`adaptador-fuente-no-disponible.ts`, la que se usa en producción
 * mientras no exista el contrato real — ver el hueco declarado más abajo).
 *
 * HUECO DECLARADO (heredado de la antigua `datos-simulados.ts`): no existe un contrato
 * OpenAPI real de "indicadores"/"tablero" para el backoffice de sistemas — buscado en
 * `servicios/erp/src/main/resources/openapi/erp.yaml` y en `docs/CasosDeUso/CU-98*.md`,
 * ninguno expone esto como API. Ver `docs/entregables/brecha-observabilidad.md` para la
 * propuesta, marcada como propuesta y no como contrato (Q-J2).
 */

// ---- Tipos de dominio (la forma que hoy espera cada pantalla) ----------------------

export type EstadoServicio = {
  id: string
  nombre: string
  estado: 'operativo' | 'degradado' | 'caido'
  disponibilidad30d: string
  presupuestoErrorRestante: string
  ultimaInterrupcion: string
  /** El instante ISO de la última interrupción, para ordenar por fecha y no por el texto formateado. */
  ultimaInterrupcionIso?: string
}

export type Despliegue = {
  id: string
  servicio: string
  version: string
  desplegadoEl: string
  desplegadoPor: string
  estado: 'exitoso' | 'en curso' | 'revertido' | 'fallido' | 'cancelado'
  /** L6 · el instante ISO de fin, para la línea de tiempo y el orden por fecha (lo trae el adaptador real). */
  terminadoIso?: string
}

export type Interruptor = { id: string; nombre: string; tocaDinero: boolean; activo: boolean }

/** `ventana` la trae el adaptador real (L6): desde y hasta ISO del historial pedido, para dibujar la línea de tiempo. */
export type DespliguesEInterruptores = { despliegues: Despliegue[]; interruptores: Interruptor[]; ventana?: { desdeIso: string; hastaIso: string } }

/** Los campos opcionales los trae el adaptador real (L6, `auditoria.respaldo_registrado`). */
export type Respaldo = {
  id: string
  origen: string
  tomadoEl: string
  ultimaRestauracionProbadaEl: string | null
  ultimaRestauracionProbadaIso?: string | null
  archivo?: string
  tamano?: string
  sha256?: string
  resultado?: 'exitoso' | 'fallido'
}

/** Un proveedor externo. Sin costo registrado en el período, `costoRealUltimoPeriodo` y `moneda` quedan vacíos (la vista dice «—»). */
export type Proveedor = { id: string; nombre: string; categoria: string; costoRealUltimoPeriodo: string; moneda: string; activo?: string; periodo?: string; mensajeria?: DatosDeMensajeria; prioridad?: number }
/** E6 · Lo propio de un proveedor de mensajería. Los de dinero no lo traen: acá son de solo lectura. */
export type DatosDeMensajeria = { codigo: string; canales: string[]; salud: string }

/** Un webhook recibido. `detalle` es el estado tal como lo registró el servicio dueño (procesado, duplicado, rechazado…). */
export type Webhook = { id: string; direccion: 'entrante' | 'saliente'; origen: string; ultimoEstado: 'ok' | 'error'; ultimaEntregaEl: string; detalle?: string; ultimaEntregaIso?: string }

/**
 * Un incidente. `estado` resume si sigue afectando (abierto) o ya se restableció (cerrado); `etapa` y `sistema` los
 * trae el adaptador real (`auditoria.incidente_operativo`): Detectado, Mitigado, Post mortem o Resuelto.
 */
export type Incidente = { id: string; titulo: string; severidad: 'sev1' | 'sev2' | 'sev3'; estado: 'abierto' | 'cerrado'; abiertoEl: string; etapa?: string; sistema?: string; abiertoElIso?: string; etapaCodigo?: string }

// ---- El error de dominio que emite la fuente no disponible -------------------------

/** Lo que rechaza cualquier puerto cuando la fuente real no está disponible: tipado, nunca un número inventado. */
export type ErrorFuenteNoDisponible = {
  readonly tipo: 'fuente-no-disponible'
  readonly mensaje: string
  readonly trazaId?: string
}

/** Con `motivo`, la pantalla dice qué falta en concreto (ver `docs/entregables/brecha-observabilidad.md`). */
export function errorFuenteNoDisponible(motivo?: string): ErrorFuenteNoDisponible {
  return {
    tipo: 'fuente-no-disponible',
    mensaje: motivo ?? 'Esta información va a aparecer acá cuando el sistema que la registra esté conectado. No es una falla y no hace falta hacer nada.',
  }
}

// ---- Los siete puertos ---------------------------------------------------------------

export interface PuertoServicios {
  obtener(): Promise<EstadoServicio[]>
}
export const PUERTO_SERVICIOS = new InjectionToken<PuertoServicios>('aportaya.sistemas.puertoServicios')

export interface PuertoDespliegues {
  obtener(): Promise<DespliguesEInterruptores>
}
export const PUERTO_DESPLIEGUES = new InjectionToken<PuertoDespliegues>('aportaya.sistemas.puertoDespliegues')

export interface PuertoRespaldos {
  obtener(): Promise<Respaldo[]>
}
export const PUERTO_RESPALDOS = new InjectionToken<PuertoRespaldos>('aportaya.sistemas.puertoRespaldos')

export interface PuertoProveedores {
  obtener(): Promise<Proveedor[]>
  /** E6 · Adaptador, latencia, error, envíos y costo de la mensajería. Sin este método, o si falla, se lee «Sin medición». */
  operacion?(): Promise<OperacionDeProveedores>
  /** E6 · Los cambios pedidos: primero los que esperan a otra persona. */
  cambios?(): Promise<CambioDeProveedor[]>
}
export const PUERTO_PROVEEDORES = new InjectionToken<PuertoProveedores>('aportaya.sistemas.puertoProveedores')

export interface PuertoWebhooks {
  obtener(): Promise<Webhook[]>
}
export const PUERTO_WEBHOOKS = new InjectionToken<PuertoWebhooks>('aportaya.sistemas.puertoWebhooks')

export interface PuertoIncidentes {
  obtener(): Promise<Incidente[]>
}
export const PUERTO_INCIDENTES = new InjectionToken<PuertoIncidentes>('aportaya.sistemas.puertoIncidentes')

/** Los tokens juntos: para que `proveedor-fuentes.ts` no pueda olvidarse de ninguno. */
export const TODOS_LOS_PUERTOS_DE_SISTEMAS = [
  PUERTO_SERVICIOS,
  PUERTO_DESPLIEGUES,
  PUERTO_RESPALDOS,
  PUERTO_PROVEEDORES,
  PUERTO_WEBHOOKS,
  PUERTO_INCIDENTES,
] as const
