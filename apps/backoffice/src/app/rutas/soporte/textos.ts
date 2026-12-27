import type { Tono } from '@aportaya/ui/tono/tono'
import type { Categoria, Estado, Evento, Prioridad } from './dominio/cu161-tickets'

/** Los textos de Soporte (CU-161). Ninguno nombra a la persona: el ticket se identifica por su código. */
export const ESTADOS: Readonly<Record<Estado, { texto: string; tono: Tono }>> = {
  ABIERTO: { texto: 'Sin tomar', tono: 'aviso' },
  EN_ATENCION: { texto: 'En atención', tono: 'info' },
  ESPERANDO_PERSONA: { texto: 'Esperando a la persona', tono: 'neutro' },
  RESUELTO: { texto: 'Resuelto', tono: 'ok' },
  CERRADO: { texto: 'Cerrado', tono: 'neutro' },
}

export const PRIORIDADES: Readonly<Record<Prioridad, { texto: string; tono: Tono }>> = {
  URGENTE: { texto: 'Urgente', tono: 'error' },
  ALTA: { texto: 'Alta', tono: 'aviso' },
  MEDIA: { texto: 'Media', tono: 'info' },
  BAJA: { texto: 'Baja', tono: 'neutro' },
}

export const CATEGORIAS: Readonly<Record<Categoria, string>> = {
  ACCESO: 'No puede entrar',
  SEGURIDAD: 'Seguridad de la cuenta',
  PAGOS: 'Pagos y aportes',
  GRUPO: 'Su pasanaku',
  BILLETERA: 'Saldo y retiros',
  TIENDA: 'Compras a aliados',
  CUENTA: 'Datos de la cuenta',
  OTRO: 'Otro tema',
}

export const REFERENCIAS: Readonly<Record<'MOVIMIENTO' | 'GRUPO' | 'COMPRA', string>> = {
  MOVIMIENTO: 'Movimiento',
  GRUPO: 'Grupo',
  COMPRA: 'Compra',
}

const nombreDe = (v: string | undefined): string =>
  (v && (ESTADOS[v as Estado]?.texto ?? PRIORIDADES[v as Prioridad]?.texto)) || v || '—'

/** Una línea del historial, en palabras. Quién la hizo va aparte. */
export function textoDelEvento(e: Evento): string {
  switch (e.tipo) {
    case 'ABIERTO':
      return 'Abrió el ticket'
    case 'MENSAJE':
      return e.porLaPersona ? 'Escribió un mensaje' : 'Respondió a la persona'
    case 'TOMADO':
      return 'Tomó el ticket'
    case 'REASIGNADO':
      return e.de ? `Reasignó de ${e.de} a ${e.a}` : `Asignó a ${e.a}`
    case 'PRIORIDAD':
      return `Cambió la prioridad de ${nombreDe(e.de)} a ${nombreDe(e.a)}`
    case 'ESTADO':
      return `Pasó de «${nombreDe(e.de)}» a «${nombreDe(e.a)}»`
    case 'NOTA':
      return 'Dejó una nota interna'
    default:
      return 'Cambió el ticket'
  }
}

export const textosDeSoporte = {
  eyebrow: 'Soporte',
  bandeja: {
    titulo: 'Tickets',
    proposito: 'Los pedidos de ayuda de las personas, con lo que vence antes arriba. Tomá uno para responderlo. Un reclamo formal no se atiende acá: está en Operación › Reclamos.',
    vistas: { SIN_ASIGNAR: 'Sin tomar', MIOS: 'Míos', TODOS: 'Todos' },
    vacio: {
      SIN_ASIGNAR: ['No hay tickets sin tomar.', 'Cuando alguien pida ayuda desde la app, aparece acá.'],
      MIOS: ['No tenés tickets a tu nombre.', 'Tomá uno de «Sin tomar» para empezar.'],
      TODOS: ['No hay tickets abiertos.', 'Para ver los terminados, elegí «Cerrado» en el filtro de estado.'],
    },
    porFiltro: 'Ningún ticket coincide con los filtros.',
    cargarMas: 'Cargar más tickets',
    hayNovedades: 'Hay cambios en la bandeja.',
    actualizar: 'Actualizar',
    propios: 'Si abriste un ticket como participante, no aparece acá: lo tiene que atender otra persona.',
  },
  alias: {
    etiqueta: 'Tu nombre para el equipo',
    ayuda: 'Lo ven tus compañeros en la bandeja y en el historial. La persona no lo ve.',
    guardar: 'Guardar nombre',
    cambiar: 'Cambiar nombre',
    falta: 'Escribí al menos 2 letras.',
  },
  ficha: {
    volver: 'Volver a la bandeja',
    conversacion: 'Conversación con la persona',
    sinTomar: 'Tomá el ticket para poder responder.',
    deOtro: (alias: string) => `Lo atiende ${alias}. Podés dejar una nota o reasignarlo.`,
    cerrado: 'El ticket está cerrado. Si la persona necesita algo más, tiene que abrir otro.',
    responder: 'Tu respuesta a la persona',
    ayudaResponder: 'La persona la recibe en la app. No escribas claves ni datos de otra persona.',
    enviar: 'Enviar a la persona',
    operacionSuya: 'Comprobamos que es de esta persona.',
    operacionSinVerificar: 'Sin verificar: no pudimos comprobar que sea de esta persona. Confirmalo antes de hablar de ella.',
    verFoto: 'Ver foto',
    anteriores: 'Ver mensajes anteriores',
    persona: 'Persona',
    soporte: 'Soporte',
    sinConexion: 'Sin conexión en vivo. Reintentamos solos; mientras, podés actualizar.',
    reconectar: 'Actualizar',
  },
  suspendida: {
    titulo: 'Esta persona tiene la cuenta suspendida.',
    aviso: 'No le digas el motivo ni si interviene otra área. Si pregunta, mandale esto, que sirve para cualquier suspensión:',
    usar: 'Usar este texto',
    /** Lo lee la persona. No habla del motivo ni promete un detalle: hay suspensiones que la app tampoco le explica. */
    paraLaPersona:
      'Tu cuenta está suspendida y por este medio no puedo darte detalles. Lo que se puede consultar sobre eso está en la app. Si necesitás ayuda con otra cosa, contame y lo vemos.',
  },
  notas: {
    titulo: 'Notas internas',
    aviso: 'Solo las ve el equipo. La persona nunca las recibe.',
    etiqueta: 'Nueva nota interna',
    guardar: 'Guardar nota',
    vacio: 'Todavía no hay notas.',
    falta: 'Escribí la nota.',
  },
  historial: { titulo: 'Historial', persona: 'La persona', sistema: 'El sistema', mas: 'Ver más historial' },
  acciones: {
    tomar: 'Tomar ticket',
    reasignar: 'Reasignar',
    prioridad: 'Cambiar prioridad',
    esperar: 'Esperar a la persona',
    retomar: 'Retomar',
    resolver: 'Resolver',
    cerrar: 'Cerrar ticket',
    motivo: 'Motivo',
    motivoAyuda: 'Queda en el historial con tu nombre. La persona no lo ve.',
    faltaMotivo: 'Escribí el motivo (al menos 3 letras).',
    aQuien: 'A quién',
    faltaQuien: 'Elegí a quién se lo pasás.',
    sinCompaneros: 'No hay otro operador con actividad reciente en Soporte.',
    mensajeResolver: 'Qué le decimos a la persona',
    mensajeResolverAyuda: 'Es obligatorio y le llega a la app. Si no quedó bien, puede responder y el ticket se reabre.',
    faltaMensaje: 'Contale a la persona cómo se resolvió.',
    mensajeEsperar: 'Qué necesitamos de la persona',
    mensajeEsperarAyuda: 'Es obligatorio: todavía no contestaste su último mensaje.',
    mensajeEsperarOpcional: 'Opcional: ya le respondiste. Si agregás algo, le llega a la app.',
    faltaPedido: 'Contale a la persona qué necesitás de ella.',
    preguntaCerrar: 'La persona ya no va a poder escribir en este ticket. No se puede deshacer.',
    preguntaEsperar: 'El plazo de resolución queda en pausa hasta que la persona responda.',
    nuevaPrioridad: 'Nueva prioridad',
    faltaPrioridad: 'Elegí una prioridad distinta de la actual.',
  },
} as const
