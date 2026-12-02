import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import type { AtaduraDeDinero } from '../../../sistemas/dominio/paso-de-seguridad-v2'
import { traducirErrorDeGobierno } from '../../../sistemas/dominio/errores-de-gobierno'
import type { RetiroEnRevision } from './cu11-retiros-en-revision'
import { textosRetiros } from '../textos'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'

/**
 * CU-11 · doble aprobación de un retiro (`aprobarRetiro`, `POST /billetera/retiros/{ordenId}/aprobacion`).
 *
 * Los tipos son los de `nucleo-financiero.yaml` (`EntradaAprobacionRetiro`, `SalidaAprobacionRetiro`). El contrato NO
 * publica un listado ni una consulta de órdenes en revisión: la pantalla trabaja con el identificador que llega en el
 * aviso de la orden y lo dice, en vez de simular una bandeja que no existe. Lo que no está en el contrato no existe acá:
 * no se agregan campos (el backend rechaza con 400 los de más).
 */
export type DesenlaceDeRetiro = 'AUTORIZADA' | 'RECHAZADA'

/**
 * `evidenciaMfa` (nucleo-financiero 1.6.0/1.7.0, EJEC-10, B-20): la evidencia step-up v2 de quien firma, atada a
 * `APROBAR_RETIRO`/`RECHAZAR_RETIRO` + la orden + lo solicitado. DOBLE DECLARADO (regla 65): el cliente generado de esta
 * rama es 1.5 y no la trae; se agrega acá hasta integrar EJEC-10 y regenerar.
 */
export type EntradaAprobacionRetiro = { desenlace: DesenlaceDeRetiro; motivo?: string; evidenciaMfa?: string }
export type SalidaAprobacionRetiro = { ordenRetiroId: string; estado: DesenlaceDeRetiro; aprobadaPor: string }

/** El motivo que acepta el contrato (`maxLength: 500`). */
export const MOTIVO_MAXIMO_RETIRO = 500

/**
 * El envío. La clave de idempotencia la gobierna el contenido (orden + desenlace + motivo): reintentar lo mismo tras
 * perder la respuesta sale con la MISMA clave y el servidor devuelve lo ya registrado; cambiar el desenlace es otra operación.
 */
export function crearAprobarRetiro(): (ordenId: string, entrada: EntradaAprobacionRetiro) => Observable<SalidaAprobacionRetiro> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (ordenId, entrada) =>
    http.post<SalidaAprobacionRetiro>(`${gateway}/billetera/retiros/${ordenId}/aprobacion`, entrada, { context: contextoIdempotente() })
}

/**
 * Lo que firma la operadora (step-up v2): el acto del desenlace, la orden y lo SOLICITADO (nucleo 1.7.0: «`monto`/`moneda`
 * (lo solicitado)»), leídos de la orden que devolvió el servidor, nunca del estado de navegación ni de lo escrito.
 */
export function ataduraDeRetiro(retiro: RetiroEnRevision, desenlace: DesenlaceDeRetiro): AtaduraDeDinero {
  return {
    acto: desenlace === 'AUTORIZADA' ? 'APROBAR_RETIRO' : 'RECHAZAR_RETIRO',
    recurso: retiro.ordenRetiroId,
    monto: retiro.solicitado.monto,
    moneda: retiro.solicitado.moneda as AtaduraDeDinero['moneda'],
  }
}

/** El rechazo y el campo al que pertenece: los del segundo factor van al código (regla 95.3), el resto arriba del formulario. */
export type RechazoDeRetiro = { mensaje: string; campo?: 'codigo' }

/** Rechazos del step-up en el núcleo (AP-CU11-02 sin evidencia, AP-CU11-07 evidencia ajena/vencida/de otro acto u orden). */
const DEL_CODIGO: Readonly<Record<string, string>> = {
  'AP-CU11-02': textosRetiros.stepUp.falta,
  'AP-CU11-07': textosRetiros.stepUp.invalida,
}

/** El rechazo del servidor en palabras de la pantalla: segundo factor, autoaprobación, ya resuelta (409 o AP-CU11-11), inexistente u otra sesión. */
export function rechazoDeRetiro(e: ErrorTraducido): RechazoDeRetiro {
  const t = textosRetiros
  const codigo = e.codigo ?? ''
  if (DEL_CODIGO[codigo]) return { mensaje: DEL_CODIGO[codigo], campo: 'codigo' }
  if (codigo.startsWith('AP-CU04-')) {
    const g = traducirErrorDeGobierno(e, e.mensaje)
    return g.campo === 'codigo' ? { mensaje: g.mensaje, campo: 'codigo' } : { mensaje: g.mensaje }
  }
  if (codigo === 'AP-CU11-17' || codigo === 'AP-SEG-01') return { mensaje: t.stepUp.sinSesionDeOperador }
  if (codigo === 'AP-CU11-10') return { mensaje: t.autoaprobacion }
  if (e.estado === 409 || codigo === 'AP-CU11-11') return { mensaje: t.yaResuelta }
  if (e.estado === 404) return { mensaje: t.noExiste }
  return { mensaje: e.mensaje }
}

/** Compatibilidad: solo el mensaje. */
export function mensajeDeRechazoDeRetiro(e: ErrorTraducido): string {
  return rechazoDeRetiro(e).mensaje
}
