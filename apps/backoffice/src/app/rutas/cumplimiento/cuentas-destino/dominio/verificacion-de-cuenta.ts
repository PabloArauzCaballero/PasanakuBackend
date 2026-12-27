import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import { traducirErrorDeGobierno } from '../../../sistemas/dominio/errores-de-gobierno'
import type { AtaduraSinMonto } from '../../../sistemas/dominio/paso-de-seguridad-v2'
import { textosCuentaDestino } from '../textos'

/**
 * P-25 · un operador de backoffice (permiso `VERIFICACION_RESOLVER`, que no es el titular) decide si una cuenta destino
 * es del titular: `verificarCuentaPorOperador`, `POST /cuentas-bancarias/{cuentaId}/verificacion-operador`, con step-up v2
 * (`VERIFICAR_CUENTA_DESTINO`, recurso = la cuenta, SIN monto) e `Idempotency-Key`.
 *
 * DOBLE DECLARADO (regla 65): el contrato es `entregas.yaml` 2.10.0 de EJEC-10 (rama `claude/mvp-ejec10-entregas-stepup`,
 * sin integrar; el cliente generado de esta rama es 2.2.0 y no tiene la operación). Los tipos de abajo son el espejo de
 * `EntradaVerificacionOperador` / `SalidaVerificacionOperador` sin un campo de más; se reemplazan por los generados al
 * integrar EJEC-10. El contrato no publica un listado de cuentas por verificar: la pantalla trabaja con el identificador.
 */
export type DecisionDeCuenta = 'VERIFICADA' | 'RECHAZADA'
export type EntradaVerificacionOperador = { decision: DecisionDeCuenta; motivo: string; evidenciaMfa?: string; huellaRevisada: string }
export type SalidaVerificacionOperador = { cuentaId: string; verificacionId: string; estado: DecisionDeCuenta; disponibleDesde?: string | null; esNueva: boolean }

/** Lo que se mira antes de decidir (`consultarCuentaPorVerificar`, entregas 7.0.0). La `huella` vuelve tal cual en `huellaRevisada`. */
export type CuentaPorVerificar = {
  cuentaId: string
  numeroEnmascarado: string
  entidadFinanciera: string
  tipoCuenta: 'AHORRO' | 'CORRIENTE' | 'BILLETERA'
  moneda: 'BOB' | 'USD'
  estado: 'PENDIENTE' | 'EN_REVISION'
  huella: string
  rechazoPrevio?: RechazoQueSeRevisa
}
/** Solo en una revisión: por qué se rechazó y sobre qué datos. Sin los datos, si la decisión es anterior a guardarlos. */
export type RechazoQueSeRevisa = { motivo: string; entidadFinanciera?: string; tipoCuenta?: string; moneda?: string }

/** `motivo` del contrato: `minLength: 10`, `maxLength: 300`. */
export const MOTIVO_MINIMO_CUENTA = 10
export const MOTIVO_MAXIMO_CUENTA = 300
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

export type CampoDeCuenta = 'cuentaId' | 'decision' | 'motivo' | 'codigo'
/** Todo lo que el contrato rechazaría, campo por campo, dicho antes de gastar un desafío (vacío si la entrada cumple). */
export function problemasDeEntrada(cuentaId: string, decision: DecisionDeCuenta | '', motivo: string): CampoDeCuenta[] {
  const largo = motivo.trim().length
  return [
    ...(UUID.test(cuentaId.trim()) ? [] : ['cuentaId' as const]),
    ...(decision === 'VERIFICADA' || decision === 'RECHAZADA' ? [] : ['decision' as const]),
    ...(largo < MOTIVO_MINIMO_CUENTA || largo > MOTIVO_MAXIMO_CUENTA ? ['motivo' as const] : []),
  ]
}
/** El primer problema, o `null` si la entrada cumple. */
export const problemaDeEntrada = (cuentaId: string, decision: DecisionDeCuenta | '', motivo: string): CampoDeCuenta | null =>
  problemasDeEntrada(cuentaId, decision, motivo)[0] ?? null

/** Lo que firma el operador: el acto sobre ESA cuenta, sin monto (la misma cuenta que va en la ruta). */
export const ataduraDeCuenta = (cuentaId: string): AtaduraSinMonto => ({ acto: 'VERIFICAR_CUENTA_DESTINO', recurso: cuentaId.trim().toLowerCase() })

/**
 * El envío. La clave de idempotencia la gobierna el contenido (cuenta + decisión + motivo + evidencia): reintentar lo mismo
 * tras perder la respuesta sale con la MISMA clave y el servidor devuelve la decisión guardada (200, `esNueva=false`).
 */
export function crearVerificarCuenta(): (cuentaId: string, entrada: EntradaVerificacionOperador) => Observable<SalidaVerificacionOperador> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (cuentaId, entrada) =>
    http.post<SalidaVerificacionOperador>(`${gateway}/cuentas-bancarias/${cuentaId.trim().toLowerCase()}/verificacion-operador`, entrada, { context: contextoIdempotente() })
}

export function crearMirarCuenta(): (cuentaId: string) => Observable<CuentaPorVerificar> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (cuentaId) => http.get<CuentaPorVerificar>(`${gateway}/cuentas-bancarias/${cuentaId.trim().toLowerCase()}/verificacion-operador`)
}

/** La cuenta cambió desde que se miró: no se decidió nada y hay que mirarla de nuevo. */
export const CUENTA_CAMBIADA = 'AP-CU18-20'

export type RechazoDeCuenta = { mensaje: string; campo?: 'codigo' | 'cuentaId' | 'motivo' | 'decision' }

const T = textosCuentaDestino.errores
/** Los códigos AP-CU18-* de `verificarCuentaPorOperador` (entregas 2.10.0) y el campo al que pertenecen (regla 95.3). */
const POR_CODIGO: Readonly<Record<string, RechazoDeCuenta>> = {
  'AP-CU18-04': { mensaje: T.noExiste, campo: 'cuentaId' },
  'AP-CU18-08': { mensaje: T.codigoFalta, campo: 'codigo' },
  'AP-CU18-09': { mensaje: T.codigoInvalido, campo: 'codigo' },
  'AP-CU18-10': { mensaje: T.titular },
  'AP-CU18-11': { mensaje: T.sinSesionDeOperador },
  'AP-CU18-12': { mensaje: T.yaDecidida },
  'AP-CU18-13': { mensaje: T.motivo, campo: 'motivo' },
  'AP-CU18-14': { mensaje: T.claveUsada },
  'AP-CU18-15': { mensaje: T.quienRechazoNoRevisa },
  'AP-CU18-16': { mensaje: T.claveUsada },
  [CUENTA_CAMBIADA]: { mensaje: T.cambio },
  'AP-SEG-01': { mensaje: T.sinSesionDeOperador },
}

/** El rechazo del servidor en palabras de la pantalla; nunca el texto crudo. Los del segundo factor (AP-CU04-*) van al código. */
export function rechazoDeCuenta(e: ErrorTraducido): RechazoDeCuenta {
  const codigo = e.codigo ?? ''
  if (POR_CODIGO[codigo]) return POR_CODIGO[codigo]
  if (codigo.startsWith('AP-CU04-')) {
    const g = traducirErrorDeGobierno(e, T.codigoInvalido)
    return g.campo === 'codigo' ? { mensaje: g.mensaje, campo: 'codigo' } : { mensaje: g.mensaje }
  }
  if (e.estado === 404) return { mensaje: T.noExiste, campo: 'cuentaId' }
  if (e.estado === 409) return { mensaje: T.yaDecidida }
  return { mensaje: traducirErrorDeGobierno(e, T.sinConfirmar).mensaje }
}

/** Para `FirmaAtada.fallo`: solo el rechazo del segundo factor va al campo del código; el resto lo ubica la pantalla. */
export function rechazoParaFirma(e: ErrorTraducido): { mensaje: string; campo?: 'codigo' } {
  const r = rechazoDeCuenta(e)
  return r.campo === 'codigo' ? { mensaje: r.mensaje, campo: 'codigo' } : { mensaje: r.mensaje }
}
