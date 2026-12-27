/** Los textos de los retiros pendientes (CU-11 / CU-149), en voz de marca. */
export const textosRetiros = {
  titulo: 'Retiros pendientes',
  proposito: 'Ver los retiros que todavía no salieron, empezando por el que más espera. Desde acá no se aprueba ni se envía nada.',
  vacio: 'No hay retiros esperando.',
  explicacionVacio: 'Cuando alguien pida un retiro, va a aparecer acá hasta que el banco lo confirme.',
  denegado: 'Los retiros pendientes los consulta quien tiene el permiso de auditoría.',
  ayudaBusqueda: 'La búsqueda y los filtros miran la página cargada: número de retiro, monto o fecha.',
  demorado: 'Un día o más',
  aTiempo: 'Menos de un día',
  yaPuedeSalir: 'Ya puede salir',
  yaSeEnvio: 'Ya se envió',
  filtroEspera: 'Espera',
  estados: { AUTORIZADA: 'Sin enviar', EN_PROCESO: 'En el banco' },
  de: { PERSONA: 'Persona', NEGOCIO: 'Negocio' },
  columnas: { horasEsperando: 'Espera hace', solicitadoEn: 'Pedido el', de: 'De', estado: 'Estado', neto: 'Monto a recibir', noAntesDe: 'Puede salir desde', ordenId: 'Retiro' },
} as const
