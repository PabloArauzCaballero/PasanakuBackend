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

/** Los grupos terminados que esperan un asiento o a los que les quedó plata (CU-215). */
export const textosCierres = {
  titulo: 'Grupos por revisar',
  proposito:
    'Grupos que terminaron y no quedaron en cero, o que esperan una entrega. Si el banco devolvió una, los demás del grupo cobran cuando se pague de nuevo o se confirme que ya no corresponde. La plata sin dueño no se reparte sola: hay que averiguar de quién es.',
  vacio: 'No hay grupos por revisar.',
  explicacionVacio: 'Todos los grupos que terminaron quedaron en cero.',
  denegado: 'Estos grupos los consulta Tesorería.',
  ayudaBusqueda: 'Busca en la página cargada por grupo, motivo o importe.',
  columnas: { recibidoEn: 'Terminó', motivo: 'Qué pasa', queda: 'Plata que quedó', grupoId: 'Grupo' },
  motivos: {
    FALTA_EL_ASIENTO_DE_UNA_ENTREGA: 'Falta el asiento de una entrega',
    FALTA_PAGAR_UNA_ENTREGA_DEVUELTA: 'El banco devolvió una entrega: hay que pagarla de nuevo o confirmar de quién es',
    QUEDA_PLATA_SIN_DUENO: 'Quedó plata sin dueño',
  },
  sinSaber: 'Todavía no se sabe',
} as const
