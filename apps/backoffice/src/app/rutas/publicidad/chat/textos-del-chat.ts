import { MotivoDenuncia } from 'clientes/angular/conversaciones/model/motivoDenuncia'
import { MensajeEstadoEnum, type Mensaje } from 'clientes/angular/conversaciones/model/mensaje'
import type { DecisionDeDenuncia, EstadoDeDenuncia } from '../dominio/cu158-denuncias-chat'

/** Los textos de la moderación del chat (CU-158), en voz de marca. Sin identificadores de personas: solo lo que la decisión necesita. */
export const MOTIVOS: Readonly<Record<MotivoDenuncia, string>> = {
  [MotivoDenuncia.Acoso]: 'Acoso',
  [MotivoDenuncia.Fraude]: 'Fraude',
  [MotivoDenuncia.ContenidoSexual]: 'Contenido sexual',
  [MotivoDenuncia.Spam]: 'Spam',
  [MotivoDenuncia.DatosPersonales]: 'Datos personales',
  [MotivoDenuncia.Otro]: 'Otro',
}

const TIPOS: Readonly<Record<string, string>> = {
  IMAGEN: 'Imagen adjunta',
  INSTANTANEA: 'Imagen instantánea',
  AUDIO: 'Audio',
  UBICACION: 'Ubicación compartida',
  SISTEMA: 'Aviso del sistema',
}

/** Lo que se muestra de un mensaje: el texto solo si sigue vigente; si fue retirado o borrado, el estado (nunca solo color). */
export function textoDelMensaje(m: Pick<Mensaje, 'estado' | 'tipo' | 'texto'>): string {
  if (m.estado === MensajeEstadoEnum.Retirado) return 'Mensaje retirado por moderación'
  if (m.estado === MensajeEstadoEnum.BorradoParaTodos || m.estado === MensajeEstadoEnum.Purgado) return 'Mensaje eliminado'
  if (m.tipo === 'TEXTO') return m.texto?.trim() || 'Mensaje sin texto'
  return TIPOS[m.tipo] ?? 'Mensaje'
}

export const textosDelChat = {
  titulo: 'Denuncias del chat',
  eyebrow: 'Publicidad',
  proposito: 'Revisá los mensajes que denunciaron los participantes del chat entre clientes y socios y decidí cada caso: si procede, el mensaje se retira; si no, vuelve a verse. Cada decisión queda con tu nombre y el motivo.',
  ayudaBusqueda: 'Busca por motivo o por el texto del mensaje, entre las denuncias cargadas.',
  sinDenuncias: 'No hay denuncias abiertas.',
  explicacionVacio: 'Cuando alguien denuncie un mensaje del chat, aparece acá para que lo revises. Para ver lo ya decidido, elegí «Procedentes» o «Improcedentes» en el filtro de estado.',
  sinDenunciasDecididas: 'No hay denuncias en este estado.',
  revisar: 'Revisar',
  revisarDe: (motivo: string) => `Revisar la denuncia por ${motivo.toLowerCase()}`,
  cargarMas: 'Cargar más denuncias',
  estados: { ABIERTA: 'Abierta', PROCEDENTE: 'Procedente', IMPROCEDENTE: 'Improcedente' } as Readonly<Record<EstadoDeDenuncia, string>>,
  columnas: { motivo: 'Motivo', mensaje: 'Mensaje denunciado', creadaEn: 'Denunciada', estado: 'Estado' },
  ficha: {
    titulo: 'Revisar denuncia',
    motivo: 'Motivo de la denuncia',
    detalle: 'Detalle de quien denunció',
    sinDetalle: 'No agregó detalle.',
    conversacion: 'Conversación',
    contexto: 'Hasta dos mensajes antes y dos después. Sin datos de contacto.',
    denunciado: 'Mensaje denunciado',
    cliente: 'Cliente',
    socio: 'Socio',
    yaResuelta: 'Esta denuncia ya está resuelta: se muestra solo para consulta.',
    retirar: 'Procedente: retirar el mensaje',
    dejar: 'Improcedente: dejar el mensaje',
  },
  decision: {
    PROCEDENTE: { titulo: 'Retirar el mensaje', confirmar: 'Retirar mensaje', pregunta: 'El mensaje se retira del chat para las dos partes y se conserva hasta la retención por si hay una apelación.' },
    IMPROCEDENTE: { titulo: 'Dejar el mensaje', confirmar: 'Dejar mensaje', pregunta: 'La denuncia se descarta y el mensaje vuelve a verse con normalidad.' },
  } as Readonly<Record<DecisionDeDenuncia, { titulo: string; confirmar: string; pregunta: string }>>,
  motivoEtiqueta: 'Motivo de tu decisión',
  motivoAyuda: 'Queda registrado con tu usuario. Máximo 500 caracteres.',
  faltaMotivo: 'Escribí el motivo de tu decisión.',
  resuelta: (d: DecisionDeDenuncia) => (d === 'PROCEDENTE' ? 'Denuncia resuelta: el mensaje quedó retirado.' : 'Denuncia resuelta: el mensaje sigue visible.'),
}
