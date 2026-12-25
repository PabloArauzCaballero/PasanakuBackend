import type { accionesDeAvisos, Aviso } from '../dominio/cu180-avisos'
import { cantidadDePersonas } from './textos-de-avisos'

/** CU-180 · lo que se puede decidir sobre un aviso, con lo que va a pasar dicho antes de confirmar. */
export type Accion = 'PEDIR' | 'APROBAR' | 'DEVOLVER' | 'PAUSAR' | 'SEGUIR' | 'CANCELAR'
export const DIALOGOS: Record<Accion, { titulo: string; boton: string; hecho: string; destructivo?: boolean }> = {
  PEDIR: { titulo: 'Pedir que lo aprueben', boton: 'Pedir aprobación', hecho: 'Listo. Ahora lo tiene que aprobar otra persona.' },
  APROBAR: { titulo: 'Aprobar el aviso', boton: 'Aprobar', hecho: 'Aprobado.' },
  DEVOLVER: { titulo: 'Devolver para corregir', boton: 'Devolver', hecho: 'Se lo devolviste a quien lo escribió, con tu motivo.' },
  PAUSAR: { titulo: 'Poner en pausa', boton: 'Pausar', hecho: 'En pausa. Lo que falta no sale hasta que lo sigas.' },
  SEGUIR: { titulo: 'Seguir enviando', boton: 'Seguir', hecho: 'Sigue saliendo desde donde quedó.' },
  CANCELAR: { titulo: 'Cancelar el aviso', boton: 'Cancelar el aviso', hecho: 'Cancelado.', destructivo: true },
}

/** `personas` sin contar llega como `undefined`: se dice en palabras, nunca un cero inventado. */
export function consecuenciaDe(accion: Accion, personas: number | undefined, fecha: string | null): string {
  switch (accion) {
    case 'PEDIR': return 'Quien lo revise va a ver esto mismo. Todavía no sale nada.'
    case 'APROBAR': {
      const aCuantas = personas === undefined ? 'las personas elegidas' : cantidadDePersonas(personas)
      return `Va a salir a ${aCuantas}. ${fecha ? `Fecha elegida: ${fecha}.` : 'Empieza ahora, o cuando termine el horario de descanso.'} Un aviso que ya salió no se puede traer de vuelta.`
    }
    case 'DEVOLVER': return 'Vuelve a quien lo escribió con lo que pongas acá.'
    case 'PAUSAR': return 'Los que ya salieron no se pueden traer de vuelta. Los que faltan esperan.'
    case 'SEGUIR': return 'Sale lo que faltaba. Nadie lo recibe dos veces.'
    case 'CANCELAR': return 'No se puede deshacer. Lo que ya salió, salió; lo que falta no sale nunca.'
  }
}

/** Aprobar y devolver llevan la edición que se está mirando: si cambió, el servidor responde conflicto. */
export function ejecutar(api: ReturnType<typeof accionesDeAvisos>, accion: Accion, a: Aviso, motivo: string): Promise<Aviso> {
  switch (accion) {
    case 'PEDIR': return api.dar(a.campanaId, 'revision')
    case 'APROBAR': return api.aprobar(a.campanaId, a.edicion)
    case 'DEVOLVER': return api.rechazar(a.campanaId, a.edicion, motivo)
    case 'PAUSAR': return api.dar(a.campanaId, 'pausa')
    case 'SEGUIR': return api.dar(a.campanaId, 'reanudacion')
    case 'CANCELAR': return api.dar(a.campanaId, 'cancelacion')
  }
}
