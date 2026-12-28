import { textosPorAutorizar } from '../por-autorizar/textos'
import type { Decision, TareaDeReclamo } from '../dominio/cu52-tareas'

const ORIGENES: Record<TareaDeReclamo['origen'], string> = { COMISION: 'Devolución de comisión rechazada', REEMBOLSO: 'Reembolso de cuota rechazado' }
const RETIRADAS: Record<TareaDeReclamo['origen'], string> = { COMISION: 'Devolución de comisión retirada por quien la pidió', REEMBOLSO: 'Reembolso de cuota retirado por quien lo pidió' }
const DECISIONES: Record<Decision, string> = {
  NO_CORRESPONDE: 'No corresponde devolver',
  SE_PIDIO_OTRA: 'Se pidió otra devolución',
  SE_VOLVIO_A_RESPONDER: 'Se le volvió a responder a la persona',
}

/** La tarea que deja en un reclamo su devolución rechazada (CU-52, R-CON-09). */
export const textosDeTareas = {
  titulo: 'Devoluciones rechazadas por atender',
  explica: 'Se pidieron por un reclamo y no se van a hacer. No se le avisa a la persona ni se reabre el reclamo: eso lo decide quien toma la tarea.',
  vacio: 'No hay devoluciones rechazadas por atender.',
  vacioExplica: 'Cuando se rechace una devolución pedida por un reclamo, aparece acá.',
  cargando: 'Cargando las tareas…',
  errorTitulo: 'No pudimos cargar las tareas de reclamos.',
  reintentar: 'Volver a intentar',
  mas: 'Ver más tareas',
  urgente: 'Urgente: a la persona ya se le contestó',
  noUrgente: 'El reclamo todavía no se contestó',
  vencida: 'Vencida',
  enPlazo: 'En plazo',
  reclamo: (codigo: string) => `Reclamo ${codigo}`,
  origen: ORIGENES,
  retirada: RETIRADAS,
  porQueSePidio: 'Por qué se había pedido',
  motivos: textosPorAutorizar.motivos,
  rechazada: 'Rechazada',
  limite: 'Atender antes de',
  tomar: 'Tomar',
  cerrar: 'Cerrar con una decisión',
  laTenesVos: 'La tenés vos.',
  tomadaPorOtra: 'La tiene otra persona.',
  laRechazaste: 'La rechazaste vos: la atiende otra persona.',
  tomada: (codigo: string) => `Tomaste la tarea del reclamo ${codigo}.`,
  resuelta: (codigo: string) => `Quedó cerrada la tarea del reclamo ${codigo}.`,
  resolucion: {
    titulo: (codigo: string) => `Cerrar la tarea del reclamo ${codigo}`,
    confirmar: 'Cerrar la tarea',
    consecuencia: 'Queda registrado con tu nombre y no se puede cambiar. No reabre el reclamo ni le contesta a la persona.',
    decisionEtiqueta: 'Qué se decidió',
    decisiones: DECISIONES,
    decisionRequerida: 'Elegí qué se decidió.',
    notaEtiqueta: 'Nota',
    notaAyuda: 'Explicá qué se decidió, en al menos 20 letras.',
    notaCorta: 'La nota necesita al menos 20 letras.',
    notaLarga: 'La nota admite hasta 500 caracteres.',
  },
} as const
