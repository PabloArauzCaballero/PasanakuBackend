import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ProveedorConOperacion } from './operacion-de-proveedor'

/** Una fila de la lista, ya en palabras. */
export type FilaDeProveedor = ProveedorConOperacion & { estado: string; salud: string; conexion: string; tarda: string; falla: string; costo: string }

export const COLUMNAS: Columna<FilaDeProveedor>[] = [
  { clave: 'nombre', titulo: 'Proveedor', ordenable: true },
  { clave: 'categoria', titulo: 'Categoría', ordenable: true },
  { clave: 'activo', titulo: 'Estado', ordenable: true },
  { clave: 'salud', titulo: 'Salud' },
  { clave: 'prioridad', titulo: 'Prioridad', numerica: true, ordenable: true },
  { clave: 'conexion', titulo: 'Conexión en uso', ordenable: true },
  { clave: 'tarda', titulo: 'Tarda (24 h)', numerica: true },
  { clave: 'falla', titulo: 'Falla (24 h)', numerica: true },
  { clave: 'costoRealUltimoPeriodo', titulo: 'Costo', numerica: true, ordenable: true },
]

/** Lo que se descarga: lo mismo que se ve, más la moneda y el costo de los mensajes en su propia columna. */
export const EXPORTABLES: ColumnaExportable<FilaDeProveedor>[] = [
  { clave: 'nombre', titulo: 'Proveedor' },
  { clave: 'categoria', titulo: 'Categoría' },
  { clave: 'estado', titulo: 'Estado' },
  { clave: 'salud', titulo: 'Salud' },
  { clave: 'prioridad', titulo: 'Prioridad' },
  { clave: 'conexion', titulo: 'Conexión en uso' },
  { clave: 'tarda', titulo: 'Tarda (24 h)' },
  { clave: 'falla', titulo: 'Falla (24 h)' },
  { clave: 'costoRealUltimoPeriodo', titulo: 'Costo del último mes' },
  { clave: 'moneda', titulo: 'Moneda' },
  { clave: 'costo', titulo: 'Costo estimado de mensajería (30 días)' },
]
