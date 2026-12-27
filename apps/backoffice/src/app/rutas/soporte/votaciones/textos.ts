import type { Tono } from '@aportaya/ui/tono/tono'
import type { EstadoDeVotacion, TipoDeVotacion } from './votaciones'

/** Los textos de «Votaciones» (CU-63). El motivo queda en el registro interno: al grupo solo le llega que se detuvo. */
export const ESTADOS: Readonly<Record<EstadoDeVotacion, { texto: string; tono: Tono }>> = {
  ABIERTO: { texto: 'Abierta', tono: 'info' },
  APROBADO: { texto: 'Aprobada', tono: 'ok' },
  EJECUTADO: { texto: 'Aplicada', tono: 'ok' },
  RECHAZADO: { texto: 'Rechazada', tono: 'neutro' },
  EXPIRADO: { texto: 'Vencida', tono: 'neutro' },
  CANCELADO: { texto: 'Cancelada', tono: 'neutro' },
}

export const TIPOS: Readonly<Record<TipoDeVotacion, string>> = {
  TRASPASO_CUPO: 'Traspasar un cupo',
  DISOLUCION: 'Terminar el grupo antes de tiempo',
}

export const textosDeVotaciones = {
  eyebrow: 'Soporte',
  titulo: 'Votaciones de los grupos',
  proposito: 'Buscá la votación de un grupo y detenela si hay un problema. Todo el grupo recibe el aviso.',
  busqueda: 'Nombre o código del grupo',
  ayuda: 'Escribí al menos 3 letras.',
  buscar: 'Buscar',
  incluirTerminadas: 'Incluir las que ya terminaron',
  inicioTitulo: 'Buscá un grupo para ver sus votaciones.',
  inicioExplicacion: 'Escribí su nombre o su código. La búsqueda no queda en la dirección de la página.',
  nadaTitulo: 'No encontramos votaciones abiertas con esa búsqueda.',
  nadaTituloTodas: 'No encontramos votaciones con esa búsqueda.',
  nadaExplicacion: 'Revisá el nombre o el código. Si la votación ya terminó, marcá «Incluir las que ya terminaron».',
  nadaExplicacionTodas: 'Revisá el nombre o el código del grupo.',
  detenida: 'Detenida por AportaYa',
  detener: 'Detener votación',
  pregunta: 'La votación se cierra y no se aplica nada. No se puede volver a abrir.',
  aviso: 'Le avisamos a todo el grupo que se detuvo, sin contarle el motivo.',
  motivo: 'Motivo',
  motivoAyuda: 'Queda en el registro con tu usuario y la fecha.',
  faltaMotivo: 'Contá el motivo con al menos 10 caracteres.',
  hecho: 'La votación quedó detenida. Le avisamos al grupo.',
} as const

export const votosDe = (n: number): string => (n === 0 ? 'Nadie votó todavía' : n === 1 ? 'Votó 1 persona' : `Votaron ${n} personas`)
