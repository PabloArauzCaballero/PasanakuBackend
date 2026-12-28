import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { textosSocios } from '../textos'
import type { DocumentoDeSocio } from './tipos'

export const FORMATO: Record<DocumentoDeSocio['tipoContenido'], string> = { 'application/pdf': 'PDF', 'image/jpeg': 'JPG', 'image/png': 'PNG' }
export const EXTENSION: Record<DocumentoDeSocio['tipoContenido'], string> = { 'application/pdf': 'pdf', 'image/jpeg': 'jpg', 'image/png': 'png' }

/** Con dos del mismo tipo, el nombre solo no dice cuál es: suma cuándo se subió, sin la zona, que ya está en la fila y no entra en 360 px. */
export function nombreDeDocumento(d: DocumentoDeSocio, todos: readonly DocumentoDeSocio[]): string {
  const tipo = textosSocios.tiposDeDocumento[d.tipo]
  return todos.filter((x) => x.tipo === d.tipo).length > 1 ? `${tipo} del ${formatearFecha(d.creadoEn).replace(' (La Paz)', '')}` : tipo
}
