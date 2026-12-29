/**
 * Los códigos con que un servicio dice «no lo hice». **Lista cerrada a propósito** (la misma regla que la app): solo estos
 * sueltan la clave de idempotencia. Cualquier otro código, o una respuesta sin código, deja la operación en duda; conservar
 * la clave de más no traba nada, y soltarla de más puede registrar dos veces. No traba porque en los servicios con
 * `aportaya.idempotencia.persistida` el servidor la libera ante cualquier respuesta que no sea 2xx, y en los demás cada operación
 * guarda su clave solo cuando se hizo.
 *
 * Quedan AFUERA los que pueden hablar de una operación hecha o en camino: «ya fue resuelto», «ya existe», «esa clave ya se
 * usó» (`AP-CU00-01`), «sigue en proceso» (`AP-CU00-02`), y los «no pudimos confirmar» (`AP-CU100-06`, `AP-CU51-08`…).
 */
const CODIGOS_DE_RECHAZO_DEFINITIVO: ReadonlySet<string> = new Set([
  // Lo que se mandó no pasó la validación: no llegó a ejecutarse.
  'AP-VAL-01', 'AP-VAL-02', 'AP-VAL-03', 'AP-VAL-04',
  // La clave se cerró al preguntar por ella: no se hizo y ya no se va a hacer.
  'AP-CU00-06',
  // Bloqueos por autoridad.
  'AP-CU17-03', 'AP-CU17-04',
  // Verificación de la cuenta de destino.
  'AP-CU18-10', 'AP-CU18-13', 'AP-CU18-15',
  // Descargos y apelaciones.
  'AP-CU25-01', 'AP-CU25-03', 'AP-CU25-05', 'AP-CU25-09',
  // Tarifario.
  'AP-CU34-01', 'AP-CU34-03', 'AP-CU34-08',
  // Conciliación de custodia, cierre diario y reclamos.
  'AP-CU50-01', 'AP-CU50-05', 'AP-CU50-06', 'AP-CU51-03', 'AP-CU51-06', 'AP-CU52-03',
  // Contabilidad: cierre de periodo, facturas y pagos a proveedor, cobros, depreciación.
  'AP-CU100-02', 'AP-CU100-03', 'AP-CU103-01', 'AP-CU103-02', 'AP-CU103-04', 'AP-CU104-02', 'AP-CU105-02', 'AP-CU105-03',
  // Parámetros.
  'AP-CU132-02', 'AP-CU132-03',
])

/** La misma operación, con la misma clave, todavía se está ejecutando en el servidor. */
export const SIGUE_EN_PROCESO = 'AP-CU00-02'

/** Estos estados no hablan de la operación (sesión, permiso, plazo, límite), traigan el código que traigan. */
const NO_HABLAN_DE_LA_OPERACION: ReadonlySet<number> = new Set([401, 403, 408, 425, 429])

export function esRechazoDefinitivo(estado: number, codigo: string | undefined): boolean {
  return estado >= 400 && estado < 500 && !NO_HABLAN_DE_LA_OPERACION.has(estado) && codigo !== undefined && CODIGOS_DE_RECHAZO_DEFINITIVO.has(codigo)
}
