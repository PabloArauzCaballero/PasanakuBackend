import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { map, switchMap, throwError, type Observable } from 'rxjs'
import {
  EntradaDesafioDeStepUpActoEnum as Acto,
  EntradaDesafioDeStepUpAudienciaEnum as Audiencia,
  EntradaDesafioDeStepUpMonedaEnum as Moneda,
  EntradaDesafioDeStepUpPropositoEnum,
  type EntradaDesafioDeStepUp,
} from 'clientes/angular/identidad/model/entradaDesafioDeStepUp'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/**
 * Step-up **v2** de un acto de dinero (B-59): la firma de la operadora se ata al acto que firma. El desafío se abre con
 * `proposito: ADMIN` más `audiencia`, `acto`, `recurso`, `monto` y `moneda`, los cinco juntos; identidad los firma tal
 * cual en la evidencia y el servicio que ejecuta los compara contra su pedido real (otra orden, otro monto u otro acto →
 * rechazo). Contrato: `identidad.yaml` 1.1.0 (`EntradaDesafioDeStepUp`, EJEC-13) y `step-up-jwt.md` §v2.
 *
 * Tipado con el cliente GENERADO de `identidad.yaml` 1.1.0 (EJEC-13 integrado en nice-mayer `8a1a6ba4f`): el espejo
 * `ContratoV2Pendiente` que lo sustituía mientras EJEC-13 no estaba integrado se borró (H6.S1.M1).
 */
export type EntradaDesafioV2 = EntradaDesafioDeStepUp

export type AudienciaDeStepUp = 'aportaya-entregas' | 'aportaya-nucleo-financiero'
export type MonedaDeStepUp = `${Moneda}`

/** Los actos de dinero del enum de 1.1.0 y el servicio que los ejecuta (su `aud`). Los de gobierno no van por acá. */
export const AUDIENCIA_DEL_ACTO = {
  AUTORIZAR_ENTREGA: 'aportaya-entregas',
  EMITIR_DESEMBOLSO: 'aportaya-entregas',
  ANULAR_DESEMBOLSO: 'aportaya-entregas',
  APROBAR_RETIRO: 'aportaya-nucleo-financiero',
  RECHAZAR_RETIRO: 'aportaya-nucleo-financiero',
} as const satisfies Partial<Record<`${Acto}`, `${Audiencia}`>>
export type ActoDeDinero = keyof typeof AUDIENCIA_DEL_ACTO

/** Lo que se firma: el acto, sobre qué recurso y por cuánto. La audiencia sale del acto, nunca la elige la pantalla. */
export type AtaduraDeDinero = { acto: ActoDeDinero; recurso: string; monto: string; moneda: MonedaDeStepUp }

/** `monto` del contrato: cadena decimal exacta, sin signo, dos decimales, hasta 12 enteros (`maxLength: 15`). */
const MONTO = /^\d{1,12}\.\d{2}$/
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const MONEDAS: readonly string[] = ['BOB', 'USD']

/** Rechazo local de una atadura que identidad rechazaría con 422 AP-CU04-12: no se gasta un desafío en ella. */
export class AtaduraInvalida extends Error {
  readonly codigo = 'ATADURA_LOCAL_INVALIDA'
  constructor(readonly motivo: 'acto' | 'recurso' | 'monto' | 'moneda') {
    super(`atadura de step-up inválida: ${motivo}`)
  }
}

/** `null` si la atadura cumple el contrato; si no, el campo que falla. */
export function problemaDeAtadura(a: AtaduraDeDinero): AtaduraInvalida['motivo'] | null {
  if (!Object.hasOwn(AUDIENCIA_DEL_ACTO, a.acto)) return 'acto'
  if (!UUID.test(a.recurso)) return 'recurso'
  if (!MONTO.test(a.monto)) return 'monto'
  if (!MONEDAS.includes(a.moneda)) return 'moneda'
  return null
}

/**
 * El cuerpo exacto del desafío v2. El recurso viaja en minúsculas: es el mismo uuid que la operación lleva en la ruta.
 * Los `as` convierten el literal al enum generado de igual valor: `satisfies` arriba garantiza que el acto y su audiencia
 * son valores del enum real de 1.1.0.
 */
export function cuerpoDelDesafio(a: AtaduraDeDinero): EntradaDesafioV2 {
  return {
    proposito: EntradaDesafioDeStepUpPropositoEnum.Admin,
    audiencia: AUDIENCIA_DEL_ACTO[a.acto] as Audiencia,
    acto: a.acto as Acto,
    recurso: a.recurso.toLowerCase(),
    monto: a.monto,
    moneda: a.moneda as Moneda,
  }
}

type SalidaDesafio = { desafioId: string; expiraEn: string }
type SalidaEvidencia = { evidencia: string; expiraEn: string; jti: string }

/**
 * Abre el desafío atado y presenta el código TOTP; devuelve la evidencia (JWT de un solo uso) que la operación lleva como
 * `evidenciaMfa`. El código no se guarda ni se registra. Una atadura fuera de contrato falla sin tocar la red.
 */
export function obtenerEvidenciaAtada(http: HttpClient, gateway: string, atadura: AtaduraDeDinero, codigo: string): Observable<string> {
  const problema = problemaDeAtadura(atadura)
  if (problema) return throwError(() => new AtaduraInvalida(problema))
  return http.post<SalidaDesafio>(`${gateway}/sesiones/desafios`, cuerpoDelDesafio(atadura), { context: contextoIdempotente() }).pipe(
    switchMap((d) => http.post<SalidaEvidencia>(`${gateway}/sesiones/desafios/${d.desafioId}/verificacion`, { factor: { tipo: 'TOTP', valor: codigo } })),
    map((s) => s.evidencia),
  )
}

/** `(atadura, codigo) => evidencia`, listo para inyectar (la vista no importa `HttpClient`). */
export function pasoDeSeguridadAtado(): (atadura: AtaduraDeDinero, codigo: string) => Observable<string> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (atadura, codigo) => obtenerEvidenciaAtada(http, gateway, atadura, codigo)
}
