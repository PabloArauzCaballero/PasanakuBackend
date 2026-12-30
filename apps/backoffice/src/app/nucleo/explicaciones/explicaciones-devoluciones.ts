import type { ExplicacionDeModulo } from './tipos'

/** Lo que se ha devuelto y lo que falta devolver (CU-14, CU-19, CU-245). */
export const vistasDeDevoluciones: ExplicacionDeModulo['vistas'] = {
  '/contabilidad/devoluciones': {
    sistemas:
      'Reversos (CU-14) y reembolsos (CU-19) en cualquier estado, cada uno leído de su servicio. Solo lectura: pedir un reverso se hace desde la operación y exige `REVERSO_SOLICITAR`; autorizarlo, `REVERSO_AUTORIZAR` y otra persona.',
    negocio:
      'La historia de cada devolución: quién la pidió, por qué, quién la aprobó o la rechazó y con qué asiento quedó.',
  },
  '/contabilidad/anulacion-de-facturas': {
    sistemas:
      'Pedidos de anulación de facturas de comisión (CU-32, `consultarAnulacionesDeFactura`). Pedir exige `FACTURA_ANULACION_PEDIR`; aprobar o rechazar, `FACTURA_ANULACION_APROBAR` (Dirección) y nunca quien la pidió (R-TAR-33). Aprobar no cambia la factura. Nace apagado.',
    negocio:
      'Cuando una factura salió mal, acá queda quién pidió anularla, por qué y quién lo aprobó. La anulación ante el servicio de impuestos todavía no se hace desde el sistema.',
  },
  '/contabilidad/restituciones': {
    sistemas:
      'Reversos autorizados que no movieron plata porque ya se había gastado (CU-245, `listarRestituciones`). Registrar un paso y autorizarlo exigen `TESORERIA_OPERAR` y dos personas distintas de las del reverso (R-BIL-62); el asiento se escribe al autorizar. Lo que falta lo calcula la base. Ninguna operación toca una billetera.',
    negocio:
      'Plata que había que devolver y ya no estaba. Acá se ve cuánto falta y se cierra de una de tres formas: volvió, se acordó que vuelva en pagos o la empresa asume la pérdida. Siempre entre dos personas y con constancia.',
  },
}
