import { hoyEnLaPaz } from '../../operacion/cierres/dominio/cu51-cierres-diarios'
import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { aCentavos } from './cu101-presupuestos'
import { ANULACION_SIN_ASENTAR, cargadorErpPorCursor, contextoConClave, type Importe, type Moneda } from './contrato-erp'

/**
 * CU-103 · Registrar y pagar una factura de proveedor.
 *
 * Contrato real: `POST /erp/facturas-de-proveedor` (`registrarFacturaDeProveedor`) y
 * `POST /erp/facturas-de-proveedor/{facturaId}/pagos` (`pagarFacturaDeProveedor`), y el
 * listado `GET /erp/facturas-de-proveedor` (`listarFacturasDeProveedor`, cursor (fechaEmision, id) descendente).
 *
 * **Segregación de funciones (`R-CTB-05`, `AP-CU103-02`).** Quien aprobó la factura no
 * puede autorizar su pago. La regla vive acá y la pantalla la consulta: el 422 del
 * backend confirma la decisión, nunca es la primera línea de defensa.
 */
export type EstadoFactura = 'REGISTRADA' | 'APROBADA' | 'PAGADA_PARCIAL' | 'PAGADA' | 'ANULADA'
/** El efectivo ya no se admite (R-CTB-16): el contrato lo conserva y el servidor lo rechaza. */
export type FormaDePago = 'TRANSFERENCIA' | 'CHEQUE'

/** `FacturaEnLista` de `erp.yaml`. El contrato NO expone quién aprobó: solo `aprobadaPorLaSesion`. */
export type FacturaDeProveedor = {
  facturaProveedorId: string
  numeroFactura: string
  terceroComercialId: string
  terceroRazonSocial: string
  ordenCompraId: string | null
  fechaEmision: string
  fechaVencimiento: string
  estado: EstadoFactura
  monto: Importe
  montoPagado: Importe
  saldoPendiente: Importe
  /**
   * Lo resuelve el BACKEND contra la sesión: cierto si esta misma cuenta aprobó la
   * factura. No se compara en el cliente porque el cliente no tiene —ni debe tener— la
   * identidad con la que el servidor decide un control de cuatro ojos.
   */
  aprobadaPorLaSesion: boolean
  /** Cierto si esta cuenta cargó la factura o dio de alta a su proveedor: no la aprueba ni la paga. También lo resuelve el servidor. */
  cargadaPorLaSesion?: boolean
  /** Cierto si esta cuenta pidió la orden de esta factura: no la aprueba. */
  pedidaPorLaSesion?: boolean
  /** Cierto si no consta quién cargó la factura, pidió su orden o dio de alta al proveedor: no se aprueba ni se paga (AP-CU103-11). */
  sinAutor?: boolean
  /** Cierto si alguien pidió anularla y falta que otra persona responda: no se aprueba ni se paga (AP-CU210-07). */
  anulacionPendiente?: boolean
  /** Cierto si su gasto no se sumó a ningún presupuesto (R-CTB-51). */
  sinAsignar?: boolean
  /** Se anuló y el libro todavía no hizo su contra-asiento. */
  anulacionSinAsentar?: boolean
  /** Ya la aprobó una persona y por su importe falta otra (R-CTB-55). Su estado sigue `REGISTRADA`. */
  esperaSegundaAprobacion?: boolean
  /** Lo que ese proveedor factura en siete días con esta, si junto llega al tope y sola no. */
  compraPartida?: Importe | null
  /** El IVA que dice la factura, si se cargó. No se calcula. */
  ivaDeclarado?: Importe | null
  /** Un pago suyo se anuló por un dato equivocado y falta volver a cargarlo: el próximo es ese (R-CTB-57). */
  pagoPorReemplazar?: boolean
  /** Falso si este ambiente todavía no registra pagos: lo dice el servidor, no se adivina por un 404. */
  pagoHabilitado?: boolean
  /** El asiento lo escribe `nucleo-financiero` (invariante 12): viaja nulo hasta que responde. */
  asientoContableId: string | null
}

/**
 * **El autorizante del pago NO viaja en el cuerpo.** `erp.yaml` ya no declara `autorizadoPor` en `EntradaPago` (y rechaza con 400 un
 * cuerpo que lo traiga): un control de segregación de funciones cuyo «quién autorizó» lo manda el cliente es falsificable con una petición
 * hecha a mano —quien aprobó la factura solo tendría que escribir otro identificador—. El servidor lo deriva del sujeto del token de la
 * sesión (`CU103FacturaDeProveedor.pagar`, `ctx.usuarioId()`) y es ese actor el que queda escrito en `pago_a_proveedor.autorizado_por`.
 */
export type EntradaPago = { monto: string; moneda: Moneda; formaPago: FormaDePago; numeroComprobante: string; corrigeAlAnulado?: true }

/** Una factura admite pago si está aprobada o pagada en parte, y no anulada (CU-103, 5). */
export function admitePago(factura: FacturaDeProveedor): boolean {
  return (factura.estado === 'APROBADA' || factura.estado === 'PAGADA_PARCIAL') && aCentavos(factura.saldoPendiente.monto) > 0
}

/**
 * `validarSegregacionAprobacionPago` (átomo de CU-103): quien aprobó no autoriza el pago.
 * El dato lo resuelve el backend contra la sesión (`aprobadaPorLaSesion`); acá solo se
 * lee. El `AP-CU103-02` del servidor confirma la decisión, nunca es la primera defensa.
 */
export function mismoAprobadorYPagador(factura: FacturaDeProveedor): boolean {
  return factura.aprobadaPorLaSesion
}

const ANULACION_PEDIDA = 'Alguien pidió anular esta factura. No se aprueba ni se paga hasta que otra persona responda.'
export const PAGOS_SIN_HABILITAR = 'En este ambiente todavía no se registran pagos. Podés cargar y aprobar facturas; el pago se registra acá cuando se habilite.'
const SIN_AUTOR = 'No consta quién cargó esta compra. Otra persona la tiene que reconfirmar en «Por reconfirmar».'

/** Por qué esta cuenta no puede pagar esta factura. `null` si sí puede. */
export function motivoParaNoPagar(factura: FacturaDeProveedor, tienePermisoDePago: boolean): string | null {
  // Primero lo que le pasa al documento: quien la cargó también tiene que ver que su pedido está en curso.
  if (factura.anulacionPendiente) return ANULACION_PEDIDA
  if (factura.pagoHabilitado === false && admitePago(factura)) return PAGOS_SIN_HABILITAR
  if (!tienePermisoDePago) return 'Registrar el pago es de Tesorería: esta cuenta no tiene CONTABILIDAD_ERP_PAGAR.'
  if (mismoAprobadorYPagador(factura)) return 'Quien aprobó la factura no puede autorizar su pago. Esta cuenta aprobó esta factura.'
  if (factura.cargadaPorLaSesion) return 'Quien cargó la factura o dio de alta al proveedor no la paga. Tiene que pagarla otra persona.'
  if (factura.sinAutor && factura.estado !== 'ANULADA' && factura.estado !== 'PAGADA') return SIN_AUTOR
  if (factura.estado === 'ANULADA') return 'La factura está anulada: no admite pagos.'
  if (factura.esperaSegundaAprobacion) return 'Por su importe le falta la segunda aprobación: se paga después.'
  if (factura.estado === 'REGISTRADA') return 'La factura todavía no está aprobada: se paga después de aprobarla.'
  if (!admitePago(factura)) return 'La factura no tiene saldo pendiente que pagar.'
  return null
}

/** Si la factura espera aprobación. */
export function esperaAprobacion(factura: FacturaDeProveedor): boolean {
  return factura.estado === 'REGISTRADA'
}

/** Por qué esta cuenta no puede aprobar una factura que espera aprobación (R-CTB-15). `null` si puede. */
export function motivoParaNoAprobar(factura: FacturaDeProveedor): string | null {
  if (factura.anulacionPendiente) return ANULACION_PEDIDA
  if (factura.sinAutor) return SIN_AUTOR
  if (factura.esperaSegundaAprobacion && factura.aprobadaPorLaSesion) return 'Ya la aprobaste. Por su importe, falta que la apruebe otra persona.'
  if (factura.cargadaPorLaSesion) return 'Quien cargó la factura o dio de alta al proveedor no la aprueba. Tiene que aprobarla otra persona.'
  if (factura.pedidaPorLaSesion) return 'Quien pidió la compra no aprueba su factura. Tiene que aprobarla otra persona.'
  return null
}

/** Lo que el libro todavía no asentó, o `null`. La que espera aprobación no tiene por qué tener asiento. */
export function facturaSinAsentar(factura: FacturaDeProveedor): string | null {
  if (factura.anulacionSinAsentar) return ANULACION_SIN_ASENTAR
  return !factura.asientoContableId && factura.estado !== 'REGISTRADA' && factura.estado !== 'ANULADA' ? 'Sin asentar' : null
}

/** Se pide anular una factura sin pagos vigentes y sin otra anulación en curso (AP-CU210-02 y 03). */
export function admiteAnulacion(factura: FacturaDeProveedor): boolean {
  return factura.estado !== 'ANULADA' && !factura.anulacionPendiente && !factura.pagoPorReemplazar && aCentavos(factura.montoPagado.monto) === 0
}

/** Un pago no puede exceder el saldo pendiente (`AP-CU103-04`). */
export function pagoExcedeElSaldo(factura: FacturaDeProveedor, monto: string): boolean {
  return aCentavos(monto) > aCentavos(factura.saldoPendiente.monto)
}

/**
 * Vencida y con saldo: la que manda en la cola de cuentas por pagar. El día que vence todavía no está vencida, y «hoy» es el
 * de La Paz: en UTC cambia a las 20:00 y la marcaba cuatro horas antes.
 */
export function vencida(factura: FacturaDeProveedor, hoyIso: string): boolean {
  return factura.estado !== 'ANULADA' && factura.fechaVencimiento < hoyEnLaPaz(new Date(hoyIso)) && aCentavos(factura.saldoPendiente.monto) > 0
}

/** Las facturas de proveedor, para la tabla: `GET /erp/facturas-de-proveedor` por cursor, de la emisión más reciente. */
export function cargadorDeFacturas(): CargadorDePagina<FacturaDeProveedor> {
  return cargadorErpPorCursor<FacturaDeProveedor>(inject(HttpClient), `${inject(GATEWAY)}/erp/facturas-de-proveedor`)
}

/** `POST /erp/facturas-de-proveedor/{facturaId}/pagos`, con clave nueva por intento. */
export function crearPagoDeFactura(): (facturaId: string, pago: EntradaPago) => Observable<FacturaDeProveedor> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (facturaId, pago) =>
    http.post<FacturaDeProveedor>(`${gateway}/erp/facturas-de-proveedor/${facturaId}/pagos`, pago, { context: contextoConClave() })
}

/** Aprueba el sujeto de la sesión, sin cuerpo: la primera vez o, en una compra grande, la segunda. */
export function crearAprobacionDeFactura(): (factura: FacturaDeProveedor) => Observable<FacturaDeProveedor> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return ({ facturaProveedorId: id, esperaSegundaAprobacion }) =>
    esperaSegundaAprobacion
      ? http.post<FacturaDeProveedor>(`${gateway}/erp/facturas-de-proveedor/${id}/segunda-aprobacion`, null, { context: contextoConClave() })
      : http.post<FacturaDeProveedor>(`${gateway}/erp/facturas-de-proveedor/${id}/aprobacion`, null, { context: contextoConClave() })
}
