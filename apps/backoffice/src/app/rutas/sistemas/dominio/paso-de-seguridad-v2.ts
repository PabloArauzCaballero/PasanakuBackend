import {
  EntradaDesafioDeStepUpActoEnum as Acto,
  EntradaDesafioDeStepUpAudienciaEnum as Audiencia,
  EntradaDesafioDeStepUpMonedaEnum as Moneda,
  EntradaDesafioDeStepUpPropositoEnum,
  type EntradaDesafioDeStepUp,
} from 'clientes/angular/identidad/model/entradaDesafioDeStepUp'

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

export type AudienciaDeStepUp = 'aportaya-entregas' | 'aportaya-nucleo-financiero' | 'aportaya-conversaciones'
export type MonedaDeStepUp = `${Moneda}`

/** Los actos de dinero del enum de 1.1.0 y el servicio que los ejecuta (su `aud`). Los sin monto van en `AUDIENCIA_SIN_MONTO`. */
const ACTOS_DEL_CONTRATO_DE_DINERO = {
  AUTORIZAR_ENTREGA: 'aportaya-entregas',
  EMITIR_DESEMBOLSO: 'aportaya-entregas',
  ANULAR_DESEMBOLSO: 'aportaya-entregas',
  APROBAR_RETIRO: 'aportaya-nucleo-financiero',
  RECHAZAR_RETIRO: 'aportaya-nucleo-financiero',
} as const satisfies Partial<Record<`${Acto}`, `${Audiencia}`>>
/** CU-162 · confirmar un reclamo de entrega. El enum generado de identidad todavía no lo trae: cuando lo traiga, va arriba. */
export const AUDIENCIA_DEL_ACTO = { ...ACTOS_DEL_CONTRATO_DE_DINERO, CONFIRMAR_RECLAMO_DE_ENTREGA: 'aportaya-conversaciones' } as const
export type ActoDeDinero = keyof typeof AUDIENCIA_DEL_ACTO

/** Lo que se firma: el acto, sobre qué recurso y por cuánto. La audiencia sale del acto, nunca la elige la pantalla. */
export type AtaduraDeDinero = { acto: ActoDeDinero; recurso: string; monto: string; moneda: MonedaDeStepUp }

/**
 * Los actos de gobierno de identidad (R10-15, `ActoDeGobierno.java`): `aud = aportaya-identidad`, SIN monto ni moneda,
 * y con `recurso` (lo que ya existe: rol, solicitud, usuario, asignación, cuenta de servicio, expediente) salvo las altas.
 */
export const AUDIENCIA_SIN_MONTO = {
  CREAR_ROL: 'aportaya-identidad',
  EDITAR_ROL: 'aportaya-identidad',
  RETIRAR_ROL: 'aportaya-identidad',
  APROBAR_SOLICITUD_DE_ROL: 'aportaya-identidad',
  RECHAZAR_SOLICITUD_DE_ROL: 'aportaya-identidad',
  ASIGNAR_ROL: 'aportaya-identidad',
  REVOCAR_ASIGNACION: 'aportaya-identidad',
  DAR_DE_BAJA_OPERADOR: 'aportaya-identidad',
  CREAR_USUARIO_INTERNO: 'aportaya-identidad',
  ACTUALIZAR_USUARIO_INTERNO: 'aportaya-identidad',
  DESBLOQUEAR_USUARIO_INTERNO: 'aportaya-identidad',
  REGISTRAR_CUENTA_DE_SERVICIO: 'aportaya-identidad',
  ROTAR_CUENTA_DE_SERVICIO: 'aportaya-identidad',
  REVOCAR_CUENTA_DE_SERVICIO: 'aportaya-identidad',
  APROBAR_RECUPERACION: 'aportaya-identidad',
  VERIFICAR_RECUPERACION_DE_PERSONA: 'aportaya-identidad',
  APROBAR_RECUPERACION_DE_PERSONA: 'aportaya-identidad',
  REVELAR_DATO_DE_PARTICIPANTE: 'aportaya-identidad',
  DECIDIR_MEDIDA: 'aportaya-identidad',
  RESOLVER_MEDIDA: 'aportaya-identidad',
  LIBERAR_ENTREGA_DE_MEDIDA: 'aportaya-identidad',
} as const satisfies Partial<Record<`${Acto}`, `${Audiencia}`>>

/**
 * La única excepción cerrada de un servicio de dinero sin monto (identidad 1.2.0, R10-26, P-25):
 * `VERIFICAR_CUENTA_DESTINO` con `aportaya-entregas`, recurso = la cuenta destino, SIN monto ni moneda.
 */
const ACTOS_DE_DINERO_SIN_MONTO = {
  VERIFICAR_CUENTA_DESTINO: 'aportaya-entregas',
} as const satisfies Partial<Record<`${Acto}`, `${Audiencia}`>>
/** E6 (identidad 2.40.0) · Cambiar un proveedor de mensajería: recurso = la huella del pedido al proponer, el cambio al aprobar. */
const ACTOS_DE_MENSAJERIA = {
  CAMBIAR_PROVEEDOR_DE_MENSAJERIA: 'aportaya-notificaciones',
} as const satisfies Partial<Record<`${Acto}`, `${Audiencia}`>>
const AUDIENCIA_DEL_ACTO_SIN_MONTO = { ...AUDIENCIA_SIN_MONTO, ...ACTOS_DE_DINERO_SIN_MONTO, ...ACTOS_DE_MENSAJERIA }
export type ActoSinMonto = keyof typeof AUDIENCIA_DEL_ACTO_SIN_MONTO
/** Las altas: no hay recurso previo y la evidencia no lo lleva (identidad rechaza uno de más con 422 AP-CU04-12). */
const ALTAS: readonly ActoSinMonto[] = ['CREAR_ROL', 'CREAR_USUARIO_INTERNO', 'REGISTRAR_CUENTA_DE_SERVICIO']
export const esAlta = (acto: ActoSinMonto): boolean => ALTAS.includes(acto)

/** Lo que se firma en un acto sin monto: el acto y, salvo en un alta, el id de lo que se toca. */
export type AtaduraSinMonto = { acto: ActoSinMonto; recurso?: string }
export type Atadura = AtaduraDeDinero | AtaduraSinMonto
const esDeDinero = (a: Atadura): a is AtaduraDeDinero => Object.hasOwn(AUDIENCIA_DEL_ACTO, a.acto)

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
export function problemaDeAtadura(a: Atadura): AtaduraInvalida['motivo'] | null {
  if (!esDeDinero(a)) return problemaSinMonto(a)
  if (!UUID.test(a.recurso)) return 'recurso'
  if (!MONTO.test(a.monto)) return 'monto'
  if (!MONEDAS.includes(a.moneda)) return 'moneda'
  return null
}

function problemaSinMonto(a: AtaduraSinMonto): AtaduraInvalida['motivo'] | null {
  if (!Object.hasOwn(AUDIENCIA_DEL_ACTO_SIN_MONTO, a.acto)) return 'acto'
  if ('monto' in a) return 'monto'
  if ('moneda' in a) return 'moneda'
  if (esAlta(a.acto)) return a.recurso === undefined ? null : 'recurso'
  return a.recurso !== undefined && UUID.test(a.recurso) ? null : 'recurso'
}

/**
 * El cuerpo exacto del desafío v2. El recurso viaja en minúsculas: es el mismo uuid que la operación lleva en la ruta.
 * Los `as` convierten el literal al enum generado de igual valor: `satisfies` arriba garantiza que el acto y su audiencia
 * son valores del enum real de 1.1.0.
 */
export function cuerpoDelDesafio(a: Atadura): EntradaDesafioV2 {
  if (!esDeDinero(a)) {
    const base = { proposito: EntradaDesafioDeStepUpPropositoEnum.Admin, audiencia: AUDIENCIA_DEL_ACTO_SIN_MONTO[a.acto] as string as Audiencia, acto: a.acto as string as Acto }
    return a.recurso === undefined ? base : { ...base, recurso: a.recurso.toLowerCase() }
  }
  return {
    proposito: EntradaDesafioDeStepUpPropositoEnum.Admin,
    audiencia: AUDIENCIA_DEL_ACTO[a.acto] as string as Audiencia,
    acto: a.acto as string as Acto,
    recurso: a.recurso.toLowerCase(),
    monto: a.monto,
    moneda: a.moneda as Moneda,
  }
}
