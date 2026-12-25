import type { ErrorTraducido } from './errores'

/**
 * Los códigos con que el servidor dice «no lo hice». **Lista cerrada a propósito** (igual que en la app móvil): solo estos
 * sueltan la clave de idempotencia. Un código nuevo o desconocido es una duda, que es el error barato: repetir con la misma
 * clave no duplica; soltarla de más puede retirar dos veces. `AP-VAL-01` y `02` también: los datos no pasaron la validación.
 */
export const RECHAZOS_DEFINITIVOS: ReadonlySet<string> = new Set([
  'AP-CU11-01', 'AP-CU11-03', 'AP-CU11-04', 'AP-CU11-05', 'AP-CU11-06', 'AP-CU11-12',
  'AP-CU139-06', 'AP-CU139-07', 'AP-CU139-10',
  'AP-CU141-03', 'AP-CU141-04',
  'AP-CU144-01', 'AP-CU144-02', 'AP-CU144-03', 'AP-CU144-04',
  'AP-CU145-01', 'AP-CU145-02', 'AP-CU145-03', 'AP-CU145-04', 'AP-CU145-07', 'AP-CU145-16',
  'AP-CU146-01',
  'AP-CU147-01', 'AP-CU147-02', 'AP-CU147-03', 'AP-CU147-04', 'AP-CU147-05', 'AP-CU147-06', 'AP-CU147-07',
  'AP-CU149-01', 'AP-CU149-02', 'AP-CU149-03', 'AP-CU149-06',
  'AP-CU167-02', 'AP-CU167-03', 'AP-CU167-04', 'AP-CU167-06',
  'AP-CU168-01', 'AP-CU168-02', 'AP-CU168-03', 'AP-CU168-04',
  'AP-CU175-05', 'AP-CU175-06',
])

/** Hablan de la ruta o el formato (`AP-VAL-03` a `05`), de la sesión, del permiso, del límite de uso, del segundo factor, de algo que no se pudo verificar o de otro retiro igual (`AP-CU11-25`): no dicen nada de la operación. */
const DE_OTRA_COSA = /^AP-(SES|SEG|LIM|CU04|VAL)-|^AP-CU11-(02|07|15|18|25)$/

export type Desenlace = 'rechazada' | 'enDuda' | 'noDiceNada'

/** Qué se sabe de una operación con efecto después de un error. Solo «rechazada» permite empezar otra. */
export function desenlace(e: ErrorTraducido): Desenlace {
  const estado = e.estado ?? 0
  if (estado < 400 || estado >= 500) return 'enDuda'
  if (e.codigo && (/^AP-VAL-0[12]$/.test(e.codigo) || RECHAZOS_DEFINITIVOS.has(e.codigo))) return 'rechazada'
  return estado === 401 || estado === 429 || (e.codigo && DE_OTRA_COSA.test(e.codigo)) ? 'noDiceNada' : 'enDuda'
}
