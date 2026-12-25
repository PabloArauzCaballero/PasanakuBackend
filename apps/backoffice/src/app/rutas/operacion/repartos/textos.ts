/** Los textos de lo que queda por pagar al terminar un grupo (CU-215), en voz de contabilidad. */
export const textosRepartos = {
  titulo: 'Pagos al terminar un grupo',
  proposito:
    'Los pagos que todavía no salieron de los grupos que terminaron: lo que le falta a cada bolsa y lo que se devuelve a quien se retiró. Salen solos cuando se resuelve el motivo; acá no se ordena ningún pago.',
  vacio: 'No hay pagos esperando.',
  explicacionVacio: 'Cada grupo que terminó ya le pagó a todos lo que correspondía.',
  denegado: 'Estos pagos los consulta Tesorería.',
  ayudaBusqueda: 'Busca en la página cargada por grupo, persona, importe, concepto o motivo.',
  columnas: {
    repartoId: 'Pago',
    creadoEn: 'Espera desde',
    tipo: 'Concepto',
    monto: 'Importe',
    motivoDeEspera: 'Por qué espera',
    grupoId: 'Grupo',
    usuarioId: 'Persona',
  },
  tipos: { COMPLETA_BOLSA: 'Completa la bolsa', DEVOLUCION: 'Devolución por retiro' },
  motivos: {
    SIN_PLATA_EN_EL_GRUPO: 'No alcanza la plata del grupo',
    SIN_BILLETERA: 'La persona no tiene billetera activa',
  },
  sinMotivo: 'Sale en la próxima corrida',
} as const
