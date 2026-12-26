import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { PagoSinAplicar as DeAportes } from 'clientes/angular/aportes/model/pagoSinAplicar'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { Origen } from './origen'
import { listaDe } from './resolver'

const MOTIVOS = {
  ORDEN_INEXISTENTE: 'No existe esa orden de cobro',
  SIN_PAGADOR: 'La orden no dice quién paga',
  IMPORTE_ILEGIBLE: 'El aviso no trae un importe legible',
  IMPORTE_DISTINTO: 'Pagó otro importe',
  ORDEN_YA_PAGADA: 'Esa orden ya estaba pagada',
  CUOTA_CERRADA: 'La cuota ya no se debía',
  PAGO_EN_PROCESO: 'La cuota se está pagando con saldo',
} satisfies Record<DeAportes['motivo'], string>

/** CU-173 · pagos por QR que no se pudieron acreditar a su cuota (`aportes`). */
export function origenCuotas(): Origen {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    pedir: listaDe<DeAportes>(`${gateway}/pagos/sin-aplicar`, (p) => ({
      id: p.id,
      monto: p.monto,
      referencia: p.referencia,
      motivo: MOTIVOS[p.motivo],
      estado: p.estado,
      entroEn: p.recibidoEn,
      // Sin orden, pagador o importe no hay cuota a la cual acreditarlo: no se ofrece.
      acciones: p.sePuedeAplicar ? ['APLICAR_A_LA_CUOTA', 'ANULAR'] : ['ANULAR'],
      propuesta: p.propuesta,
    })),
    // La clave la gobierna el contenido: reintentar la misma propuesta no crea otra.
    proponer: (id, accion, motivo) => http.post(`${gateway}/pagos/sin-aplicar/${encodeURIComponent(id)}/resoluciones`, { accion, motivo }, { context: contextoIdempotente() }),
    aprobar: (id) => http.post<void>(`${gateway}/pagos/sin-aplicar/resoluciones/${encodeURIComponent(id)}/aprobacion`, {}),
    rechazar: (id, motivo) => http.post<void>(`${gateway}/pagos/sin-aplicar/resoluciones/${encodeURIComponent(id)}/rechazo`, { motivo }),
    textos: {
      vacio: 'No hay cuotas pagadas sin aplicar.',
      explicacionVacio: 'Todo lo que la pasarela confirmó está acreditado a su cuota.',
      aplicado: { valor: 'APLICADO', texto: 'Aplicado' },
      anulado: 'ANULADO',
      acciones: { APLICAR_A_LA_CUOTA: 'Acreditarlo a la cuota', ANULAR: 'Anularlo: esa plata no entró' },
      consecuencias: {
        APLICAR_A_LA_CUOTA: 'Lo que entró se suma a la cuota de esa orden y la persona recibe el aviso de que ya está.',
        ANULAR: 'Se deshace el asiento. Es solo para un aviso repetido: revisá antes que el extracto del banco no muestre ese ingreso.',
      },
      noSePuede: 'La cuota ya no admite este pago. Rechazá la propuesta y dejalo pendiente.',
      sinDestino: 'Si la plata entró y no es de esa cuota, dejalo pendiente: todavía no está definido a dónde vuelve.',
    },
  }
}
