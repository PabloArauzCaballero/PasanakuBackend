import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { RecargaSinAcreditar } from 'clientes/angular/nucleo-financiero/model/recargaSinAcreditar'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { Origen, PagoSinAplicar } from './origen'
import { listaDe } from './resolver'

const MOTIVOS = {
  IMPORTE_DISTINTO: 'Pagó otro importe',
  LIMITE_SUPERADO: 'Superaba su tope el día en que pagó',
  BILLETERA_NO_OPERATIVA: 'La billetera está cerrada o cerrándose',
  ORDEN_CERRADA: 'La recarga ya estaba rechazada o devuelta',
  SEGUNDO_PAGO: 'La recarga ya estaba pagada',
  SIN_CUENTA_CONTABLE: 'Esa moneda no tiene cuenta contable',
} satisfies Record<RecargaSinAcreditar['motivo'], string>

const ESTADOS = { PENDIENTE: 'PENDIENTE', ACREDITADA: 'APLICADO', ANULADA: 'ANULADO' } satisfies Record<RecargaSinAcreditar['estado'], PagoSinAplicar['estado']>

/** CU-174 · recargas que el banco cobró y no se pudieron sumar al saldo (`nucleo-financiero`). */
export function origenRecargas(): Origen {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    pedir: listaDe<RecargaSinAcreditar>(`${gateway}/billetera/recargas-sin-acreditar`, (r) => ({
      id: r.id,
      monto: r.monto,
      referencia: r.referencia,
      motivo: MOTIVOS[r.motivo],
      estado: ESTADOS[r.estado],
      entroEn: r.pagadaEn,
      acciones: ['ACREDITAR', 'ANULAR'],
      propuesta: r.propuesta,
    })),
    // La clave la gobierna el contenido: reintentar la misma propuesta no crea otra.
    proponer: (id, accion, motivo) => http.post(`${gateway}/billetera/recargas-sin-acreditar/${encodeURIComponent(id)}/resoluciones`, { accion, motivo }, { context: contextoIdempotente() }),
    aprobar: (id) => http.post<void>(`${gateway}/billetera/recargas-sin-acreditar/resoluciones/${encodeURIComponent(id)}/aprobacion`, {}),
    rechazar: (id, motivo) => http.post<void>(`${gateway}/billetera/recargas-sin-acreditar/resoluciones/${encodeURIComponent(id)}/rechazo`, { motivo }),
    textos: {
      vacio: 'No hay recargas pagadas sin acreditar.',
      explicacionVacio: 'Todo lo que el banco cobró ya está en el saldo de cada persona.',
      aplicado: { valor: 'ACREDITADA', texto: 'Acreditada' },
      anulado: 'ANULADA',
      acciones: { ACREDITAR: 'Sumarla al saldo', ANULAR: 'Anularla: esa plata no entró' },
      consecuencias: {
        ACREDITAR: 'Lo que el banco cobró se suma al saldo de la persona. Si todavía supera su tope, no se va a poder aprobar.',
        ANULAR: 'Se deshace el asiento. Revisá antes que el extracto del banco no muestre ese ingreso.',
      },
      noSePuede: 'La billetera todavía no admite este importe: supera un tope, está cerrada o falta la cuenta contable. Queda pendiente.',
      sinDestino: 'Si la plata entró y no se puede sumar al saldo, dejala pendiente: todavía no está definido a dónde vuelve.',
    },
  }
}
