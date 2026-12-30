export const textosPermiso = {
  titulo: 'Devolución de un negocio en revisión',
  proposito: 'Dejar salir una sola devolución de un negocio frenado, sin liberarlo. La pide una persona y la aprueba otra; después la autoriza quien autoriza reversos.',
  solicitud: 'Número de la solicitud de reverso',
  ayudaSolicitud: 'Te lo pasa quien pidió el reverso.',
  solicitudInvalida: 'Ese número no tiene la forma de una solicitud. Copialo entero.',
  motivo: 'Por qué tiene que salir esta devolución',
  ayudaMotivo: 'Al menos 20 caracteres. Sin datos de personas.',
  motivoCorto: 'Explicalo con al menos 20 caracteres.',
  pedir: 'Pedir el permiso',
  aprobar: 'Aprobar el pedido de otra persona',
  hecho: {
    PEDIDO: 'Quedó pedido. Falta que otra persona de Cumplimiento lo apruebe.',
    APROBADO: 'Quedó aprobado. La devolución se puede autorizar una vez.',
    USADO: 'Ese permiso ya se usó: la devolución salió.',
  },
  errores: {
    'AP-CU14-16': 'No se puede: la función está apagada, la devolución no está esperando o no necesita permiso, o falta que otra persona lo pida.',
    'AP-CU14-17': 'No podés firmar este permiso: ya firmaste la otra parte o tenés relación con el negocio.',
    'AP-CU11-26': 'No pudimos comprobar quién puede firmar. No se firmó nada: probá de nuevo en un momento.',
    generico: 'No se pudo completar. Probá de nuevo en un momento.',
  } as Record<string, string>,
} as const
