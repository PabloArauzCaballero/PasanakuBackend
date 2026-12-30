export const textosRecargosSobrantes = {
  titulo: 'Recargos que sobraron',
  proposito: 'Repartir entre las personas de un grupo cerrado los recargos por atraso que sobraron del fondo. Una persona lo prepara y otra lo autoriza.',
  grupo: 'Identificador del grupo',
  ayudaDelGrupo: 'Lo copiás de la ficha del grupo.',
  grupoMalEscrito: 'Ese identificador no está completo.',
  preparar: 'Preparar el reparto',
  autorizar: 'Autorizar el reparto',
  confirmar: {
    preparar: '¿Preparar el reparto de este grupo? Todavía no se mueve plata: lo tiene que autorizar otra persona.',
    autorizar: '¿Autorizar el reparto de este grupo? La plata sale del fondo y no se puede deshacer.',
  },
  si: 'Sí, confirmar',
  no: 'Cancelar',
  hecho: { preparar: 'Quedó preparado y espera la autorización de otra persona:', autorizar: 'Reparto autorizado:' },
} as const
