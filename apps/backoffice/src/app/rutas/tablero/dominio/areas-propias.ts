/**
 * Los tableros de área que no tienen catálogo fijo: qué indicadores entran lo dice el servidor
 * (`GET /indicadores/disponibles`), que ya filtra por el permiso de quien pregunta.
 */
import type { NombreDeIcono } from '@aportaya/ui/icono/icono'
import type { Area } from '../propios/armado'

export type AreaPropia = 'contabilidad' | 'riesgos' | 'cumplimiento' | 'operaciones' | 'soporte' | 'marketing'

export type DefinicionDeArea = { area: Area; permiso: string; titulo: string; proposito: string; icono: NombreDeIcono }

export const AREAS_PROPIAS: Readonly<Record<AreaPropia, DefinicionDeArea>> = {
  contabilidad: { area: 'CONTABILIDAD', permiso: 'TABLERO_CONTABILIDAD_VER', titulo: 'Tablero de contabilidad', proposito: 'El cierre, los asientos y lo que falta cuadrar.', icono: 'libro' },
  riesgos: { area: 'RIESGOS', permiso: 'TABLERO_RIESGOS_VER', titulo: 'Tablero de riesgos y mora', proposito: 'La mora, su recuperación y lo que cubre el fondo de garantía.', icono: 'mora' },
  cumplimiento: { area: 'CUMPLIMIENTO', permiso: 'TABLERO_CUMPLIMIENTO_VER', titulo: 'Tablero de cumplimiento', proposito: 'Lo que espera revisión y los plazos que corren.', icono: 'escudo' },
  operaciones: { area: 'OPERACIONES', permiso: 'TABLERO_OPERACIONES_VER', titulo: 'Tablero de operaciones', proposito: 'Los avisos que salieron, los que fallaron y lo que quedó en cola.', icono: 'actividad' },
  soporte: { area: 'SOPORTE', permiso: 'TABLERO_SOPORTE_VER', titulo: 'Tablero de soporte', proposito: 'Los reclamos que entran, los que se resuelven y en cuánto tiempo.', icono: 'persona' },
  marketing: { area: 'MARKETING', permiso: 'TABLERO_MARKETING_VER', titulo: 'Tablero de marketing', proposito: 'Campañas, anuncios y comercios.', icono: 'megafono' },
}

/** Además del permiso del área, entran quienes ven todos los tableros (Dirección y Auditoría); el servidor decide qué ven. */
export const PERMISO_DE_TODOS_LOS_TABLEROS = 'TABLERO_VER'
