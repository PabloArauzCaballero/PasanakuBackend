/** Los textos de la bandeja de recargas (CU-10), en voz de marca. */
export const textosRecargas = {
  bandeja: {
    titulo: 'Recargas de saldo',
    proposito:
      'Las recargas que las personas pidieron, de la más nueva a la más antigua. Una orden pendiente vence sola; una acreditada ya movió el saldo y tiene su asiento en el mayor.',
    vacio: 'Todavía no hay recargas.',
    explicacionVacio: 'Cuando alguien pida una recarga de saldo va a aparecer acá, con su estado.',
    denegado: 'Esta bandeja es de quien tiene el permiso de ver recargas.',
    ayudaBusqueda: 'Busca en la página cargada por identificador de la orden, estado, medio, monto o fecha.',
    columnas: {
      solicitadaEn: 'Pedida el',
      estado: 'Estado',
      medio: 'Medio',
      bruto: 'Pagado',
      acreditara: 'Acredita',
      expiraEn: 'Vence',
      ordenRecargaId: 'Orden de recarga',
    },
  },
} as const
