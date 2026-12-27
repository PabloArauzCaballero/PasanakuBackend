import type { ErrorTraducido } from '../../../nucleo/errores'

/** Lo que comparten las dos pestañas, en voz de marca. Lo propio de cada una está en su `Origen`. */
export const textosPagosSinAplicar = {
  titulo: 'Pagos sin aplicar',
  proposito:
    'Plata que entró y no llegó a su destino: una cuota o el saldo de una persona. Queda anotada en el libro hasta que se decide qué hacer. Una persona propone y otra aprueba. También los recargos por mora que se pagaron y no correspondían.',
  denegado: 'Esta bandeja es de Tesorería.',
  ayudaBusqueda: 'Busca en la página cargada por referencia, monto, motivo o fecha.',
  estado: 'Estado',
  pendiente: 'Pendiente',
  anulado: 'Anulado',
} as const

/** El código dice qué pasó; el texto, qué hacer (95.2.3). Nunca el mensaje crudo del servidor. */
export function traducirFallo(e: Partial<ErrorTraducido>, que: string, noSePuede: string): { mensaje: string } {
  switch (e.codigo) {
    case 'AP-CU173-01':
    case 'AP-CU173-02':
    case 'AP-CU174-01':
    case 'AP-CU174-02':
      return { mensaje: 'Otra persona ya lo resolvió o tiene una propuesta sin revisar. Cerrá y actualizá la lista.' }
    case 'AP-CU173-03':
    case 'AP-CU174-03':
      return { mensaje: 'Lo propusiste vos: lo tiene que revisar otra persona de Tesorería.' }
    case 'AP-CU173-04':
    case 'AP-CU174-04':
      return { mensaje: noSePuede }
    default:
      return { mensaje: e.estado === 403 ? 'No tenés permiso para resolver pagos.' : `${que} Probá de nuevo; lo que escribiste sigue acá.` }
  }
}

/** CU-19 y CU-25 · la pestaña de recargos por devolver. */
export const textosRecargos = {
  titulo: 'Recargos por devolver',
  denegado: 'Esta bandeja es de Tesorería.',
  ayudaBusqueda: 'Busca en la página cargada por pago, monto o fecha.',
  vacio: 'No hay recargos por devolver.',
  explicacionVacio: 'Aparecen acá cuando se acepta el descargo de alguien que ya había pagado el recargo por mora.',
  sinPedir: 'Sin pedir',
  pedida: 'Pedida: espera a otra persona',
  laPediste: 'La pediste vos: la aprueba otra persona',
  otroCanal: 'No se pagó con saldo: resolvelo con Soporte',
  pedidaOk: 'Devolución pedida. La plata sale cuando otra persona la apruebe.',
  yaPedida: 'Ese recargo ya se pidió o ya se devolvió. Actualizamos la lista.',
  sinPermiso: 'No tenés permiso para pedir devoluciones.',
  fallo: 'No pudimos pedir la devolución. Probá de nuevo.',
} as const
