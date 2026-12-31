export const textosPartidas = {
  titulo: 'Partidas a aclarar',
  proposito: 'Devolver la plata que quedó sin imputar a quien la pagó. Una persona propone la devolución y otra la autoriza.',
  origenes: { APORTE: 'Aporte que sobró', REPOSICION: 'Reposición que sobró', SOBRANTE: 'Sobrante del pozo' } as Record<string, string>,
  situaciones: { pendiente: 'Sin propuesta', propuesta: 'Espera autorización', sinDestino: 'No consta quién la pagó' },
  esMia: 'La propusiste vos: la autoriza otra persona.',
  destino: 'Billetera de quien la pagó',
  botones: { proponer: 'Proponer', autorizar: 'Autorizar' },
  acciones: { proponer: 'Proponer devolución', autorizar: 'Autorizar devolución' },
  confirmar: { proponer: 'Enviar propuesta', autorizar: 'Autorizar y devolver' },
  consecuencia: {
    proponer: 'Todavía no se mueve plata: la tiene que autorizar otra persona.',
    autorizar: 'La plata se devuelve ahora y no se puede deshacer.',
  },
  motivo: 'Motivo',
  ayudaDelMotivo: 'Contá qué revisaste. Queda registrado con tu usuario. Hasta 200 caracteres.',
  motivoRechazado: 'Revisá el motivo: es obligatorio y entra en 200 caracteres.',
  rechazo: {
    proponer: 'No se pudo proponer. Puede que ya tenga una propuesta, que ya no esté pendiente o que no conste quién la pagó.',
    autorizar:
      'No se pudo autorizar. Puede que la hayas propuesto vos, que sea a tu favor, que ya la haya resuelto otra persona o que no se pueda confirmar a quién le vuelve.',
  },
  hecho: { proponer: 'Propuesta enviada: espera la autorización de otra persona.', autorizar: 'Devolución autorizada.' },
  apagado: {
    titulo: 'Las partidas a aclarar están apagadas.',
    explicacion: 'Esta función se enciende junto con el fondo separado del grupo, que hoy está apagado. No hay nada para hacer acá.',
  },
  denegado: 'Esta bandeja es de quien prepara o autoriza el reparto de recargos.',
  vacio: 'No hay partidas a aclarar.',
  explicacionDelVacio: 'Cuando quede plata sin imputar en el fondo de un grupo, aparece acá.',
} as const
