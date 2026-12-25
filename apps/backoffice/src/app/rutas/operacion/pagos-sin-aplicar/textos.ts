import type { ErrorTraducido } from '../../../nucleo/errores'
import type { AccionDeResolucion, PagoSinAplicar } from './dominio/cu173-pagos-sin-aplicar'

/** Los textos de CU-173, en voz de marca. */
export const textosPagosSinAplicar = {
  titulo: 'Pagos sin aplicar',
  proposito:
    'Plata que la pasarela confirmó y no se pudo acreditar a ninguna cuota. Ya está en el libro, salvo la que llegó sin importe; falta decidir a qué corresponde. Una persona propone y otra aprueba.',
  vacio: 'No hay pagos sin aplicar.',
  explicacionVacio: 'Todo lo que la pasarela confirmó está acreditado a su cuota.',
  denegado: 'Esta bandeja es de Tesorería.',
  ayudaBusqueda: 'Busca en la página cargada por referencia, monto, motivo o fecha.',
  estado: 'Estado',
  estados: { PENDIENTE: 'Pendiente', APLICADO: 'Aplicado', ANULADO: 'Anulado' } satisfies Record<PagoSinAplicar['estado'], string>,
  motivos: {
    ORDEN_INEXISTENTE: 'No existe esa orden de cobro',
    SIN_PAGADOR: 'La orden no dice quién paga',
    IMPORTE_ILEGIBLE: 'El aviso no trae un importe legible',
    IMPORTE_DISTINTO: 'Pagó otro importe',
    ORDEN_YA_PAGADA: 'Esa orden ya estaba pagada',
    CUOTA_CERRADA: 'La cuota ya no se debía',
    PAGO_EN_PROCESO: 'La cuota se está pagando con saldo',
  } satisfies Record<PagoSinAplicar['motivo'], string>,
  acciones: { APLICAR_A_LA_CUOTA: 'Acreditarlo a la cuota', ANULAR: 'Anularlo: esa plata no entró' } satisfies Record<AccionDeResolucion, string>,
  consecuencias: {
    APLICAR_A_LA_CUOTA: 'Lo que entró se suma a la cuota de esa orden y la persona recibe el aviso de que ya está.',
    ANULAR: 'Se deshace el asiento. Es solo para un aviso repetido: revisá antes que el extracto del banco no muestre ese ingreso.',
  } satisfies Record<AccionDeResolucion, string>,
  sinDestino: 'Si la plata entró y no es de esa cuota, dejalo pendiente: todavía no está definido a dónde vuelve.',
} as const

/** El código dice qué pasó; el texto, qué hacer (95.2.3). Nunca el mensaje crudo del servidor. */
export function traducirFallo(e: Partial<ErrorTraducido>, que: string): { mensaje: string } {
  switch (e.codigo) {
    case 'AP-CU173-01':
    case 'AP-CU173-02':
      return { mensaje: 'Otra persona ya lo resolvió o tiene una propuesta sin revisar. Cerrá y actualizá la lista.' }
    case 'AP-CU173-03':
      return { mensaje: 'Lo propusiste vos: lo tiene que revisar otra persona de Tesorería.' }
    case 'AP-CU173-04':
      return { mensaje: 'La cuota ya no admite este pago. Rechazá la propuesta y dejalo pendiente.' }
    default:
      return { mensaje: e.estado === 403 ? 'No tenés permiso para resolver pagos.' : `${que} Probá de nuevo; lo que escribiste sigue acá.` }
  }
}
