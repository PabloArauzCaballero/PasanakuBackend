import { desdeCuando } from '@aportaya/ui/fecha/fecha'

/**
 * Traducción de `AP-CU<NN>-<nn>` a lenguaje humano, accionable y sin el texto crudo del backend (regla 95.2.3).
 * Un 403/404 dice «no está disponible para tu rol» sin confirmar si el recurso existe. Un 501 (la operación está
 * declarada en el contrato pero el servicio todavía no la implementa) se muestra como «todavía no disponible».
 */
export type ErrorTraducido = {
  mensaje: string
  codigo?: string
  estado?: number
  trazaId?: string
  sinConexion?: boolean
  tiempoAgotado?: boolean
  /** El `detalle` del contrato (p. ej. `{ campo: 'nit' }` en AP-CU146-01). Nunca se muestra tal cual. */
  detalle?: Record<string, unknown>
}

export const CATALOGO: Readonly<Record<string, string>> = {
  'AP-CU04-01': 'El correo o la clave no coinciden. Revisalos y probá de nuevo.',
  'AP-CU04-02': 'Tu cuenta quedó bloqueada por intentos fallidos. Esperá unos minutos o pedí ayuda a quien te invitó.',
  'AP-CU04-03': 'Falta el código de tu aplicación de autenticación.',
  'AP-CU04-04': 'Ese código no coincide o ya venció. Esperá el siguiente de tu aplicación y probá de nuevo.',
  'AP-CU04-05': 'Hiciste demasiados intentos. Esperá unos minutos antes de volver a probar.',
  'AP-CU04-08': 'Ese pedido de código venció o ya se usó. Escribí un código nuevo y probá de nuevo.',
  'AP-CU04-15': 'No pudimos enviarte el correo. Esperá un momento y probá de nuevo.',
  'AP-CU04-17': 'Ahora no podemos mandarte el código. Todavía no se hizo nada: probá de nuevo en un minuto.',
  'AP-CU09-02': 'Esa clave no sirve: usá una más larga y que no contenga tu teléfono ni tu documento.',
  'AP-CU09-03': 'Esa clave ya la usaste antes. Elegí una distinta.',
  'AP-CU09-04': 'Este enlace ya no sirve: pudo vencer, haberse usado o no ser válido. Pedí una invitación nueva a quien administra tu negocio.',
  'AP-CU11-01': 'El monto supera tu saldo disponible. Revisá cuánto podés retirar.',
  'AP-CU11-02': 'Falta confirmar con tu segundo factor.',
  'AP-CU11-03': 'La cuenta del negocio cambió hace poco y todavía está en período de seguridad. Vas a poder retirar cuando termine.',
  'AP-CU11-07': 'La confirmación con tu segundo factor no sirve o ya se usó. Pedí un código nuevo.',
  'AP-CU139-06': 'Esta compra se cerró o el cliente pidió cancelarla: no entregues el producto.',
  'AP-CU139-07': 'El plazo de esta compra venció y el dinero ya volvió al cliente. No entregues el producto.',
  'AP-CU139-08': 'Esta confirmación ya se registró con otros datos. Actualizá la pantalla antes de repetirla.',
  'AP-CU139-09': 'La entrega quedó confirmada, pero el pago todavía no se completó. Lo reintentamos solos: no hace falta repetirla.',
  'AP-CU139-10': 'La billetera rechazó el pago de esta compra. Escribinos para revisarlo antes de entregar.',
  'AP-CU141-03': 'La respuesta no se puede publicar así: revisala sin datos de contacto ni palabras ofensivas y probá de nuevo.',
  'AP-CU141-04': 'Esta reseña ya tiene una respuesta: se responde una sola vez.',
  'AP-CU143-02': 'Esta operación ya se registró con otros datos. Actualizá la pantalla antes de repetirla.',
  'AP-CU144-01': 'No pudimos leer la planilla. Bajá la plantilla y copiá ahí tus productos, sin cambiar los encabezados ni su orden.',
  'AP-CU144-02': 'La importación tiene filas con errores. Corregilas en la planilla y volvé a cargarla.',
  'AP-CU144-03': 'Esta importación ya se confirmó o se descartó. Cargá una planilla nueva.',
  'AP-CU144-04': 'Tu negocio no está habilitado para cargar productos. Escribinos para revisarlo.',
  'AP-CU145-01': 'Esa persona ya es usuaria de tu negocio.',
  'AP-CU145-02': 'Todavía no se pueden invitar usuarios: tu negocio tiene que estar activo y con al menos un producto.',
  'AP-CU145-03': 'Solo un administrador de tu negocio puede hacer esto.',
  'AP-CU145-04': 'Tu negocio no puede quedarse sin un administrador activo. Designá a otra persona antes.',
  'AP-CU145-05': 'No pudimos registrar la invitación ahora. Probá de nuevo en un momento: no se duplica.',
  'AP-CU145-16': 'Tu acceso a este negocio no tiene un rol asignado. Pedile a quien administra el negocio que te invite de nuevo.',
  'AP-CU145-07': 'Ese correo pertenece al personal de AportaYa. Usá el correo de la persona en tu negocio.',
  'AP-CU146-01': 'Ese dato lo cambia Operaciones. Escribinos si hay que corregirlo.',
  'AP-CU147-01': 'El producto cambió de estado mientras tanto. Actualizá la lista y probá de nuevo.',
  'AP-CU147-02': 'El producto todavía no fue aprobado por moderación. Vas a poder publicarlo cuando lo aprueben.',
  'AP-CU147-03': 'Esa categoría no existe o no está activa. Elegí otra.',
  'AP-CU147-04': 'Tu rol no puede gestionar productos.',
  'AP-CU147-05': 'La imagen tiene que ser JPEG, PNG o WebP, abrirse bien y no pasar de 25 megapíxeles.',
  'AP-CU147-06': 'El producto ya tiene el máximo de 10 fotos. Quitá una para sumar otra.',
  'AP-CU147-09': 'No pudimos guardar la foto. Lo demás sigue como estaba: probá de nuevo en un momento.',
  'AP-CU147-07': 'Las fotos cambiaron mientras tanto. Ya las actualizamos: ordenalas de nuevo.',
  'AP-CU148-01': 'Tu rol no puede ver las ventas ni la billetera del negocio.',
  'AP-CU148-02': 'No pudimos confirmar que representás a este negocio. Probá de nuevo en un momento.',
  'AP-CU149-01': 'Los retiros todavía no están habilitados para tu negocio.',
  'AP-CU149-02': 'Solo un administrador de tu negocio puede retirar.',
  'AP-CU149-03': 'La cuenta bancaria del negocio todavía no está verificada. Operaciones la revisa antes del primer retiro.',
  'AP-CU150-01': 'El período elegido no es válido: puede abarcar hasta un año.',
  'AP-CU150-02': 'Tu rol no puede ver la analítica del negocio.',
  'AP-CU167-02': 'Ese código no coincide. Pedile al cliente que te lo muestre de nuevo.',
  'AP-CU167-03': 'Ese código venció o ya no sirve. Pedile al cliente que genere uno nuevo en su app.',
  'AP-CU167-04': 'Hubo demasiados intentos con ese código. Pedile al cliente que genere uno nuevo en su app.',
  'AP-CU167-05': 'No podemos comprobar códigos en este momento. No entregues el producto todavía y probá de nuevo en unos minutos.',
  'AP-CU167-06': 'Tu rol no puede confirmar entregas. Pedíselo a alguien de Ventas o de Administración.',
  'AP-CU175-05': 'Tu paquete no admite más. Cerrar algo no libera el lugar: pedinos cambiar de paquete.',
  'AP-CU175-06': 'Tu paquete no incluye esto. Pedinos cambiar de paquete.',
  'AP-CU168-01': 'No tenés permiso para crear o cambiar sucursales. Pedíselo a quien administra el negocio.',
  'AP-CU168-02': 'Revisá el horario: hay tramos que se pisan o que cierran antes de abrir.',
  'AP-CU168-03': 'Ya tenés una sucursal con ese nombre. Usá otro para que el cliente no se confunda.',
  'AP-CU168-04': 'Tu negocio llegó al máximo de sucursales.',
}

/** La clave de idempotencia ya está en uso, o el servidor cortó por tiempo: solo con estos estados. */
const DE_LA_CLAVE: Readonly<Record<string, string>> = {
  '409 AP-CU00-01': 'Un envío anterior quedó registrado con otros datos. Actualizá la pantalla y revisá antes de repetir.',
  '409 AP-CU00-02': 'Tu pedido anterior todavía se está procesando. Esperá unos segundos.',
  '503 AP-CU00-03': 'Todavía no sabemos si quedó registrado. Esperá unos segundos.',
  '503 AP-CU00-04': 'Todavía no sabemos si quedó registrado. Esperá unos segundos.',
}

/** El código por correo no salió porque falta esperar: `detalle.desde` dice desde cuándo pedir otro. */
const FALTA_ESPERAR = new Set(['AP-CU04-15', 'AP-CU04-17'])

export function mensajeDe(codigo: string | undefined, estado: number, detalle?: Record<string, unknown>): string {
  const desde = codigo && FALTA_ESPERAR.has(codigo) ? desdeCuando(detalle?.['desde']) : null
  if (desde) return `Por ahora no podemos mandarte otro código. Volvé a pedirlo a partir del ${desde}.`
  const deLaClave = DE_LA_CLAVE[`${estado} ${codigo}`]
  if (deLaClave) return deLaClave
  if (codigo && CATALOGO[codigo]) return CATALOGO[codigo]
  switch (estado) {
    case 401: return 'Tu sesión venció. Volvé a ingresar.'
    case 403: case 404: return 'Esto no está disponible para tu rol o ya no existe.'
    case 409: return 'Esto cambió mientras tanto. Actualizá la pantalla antes de repetirlo.'
    case 429: return 'Hiciste demasiados intentos seguidos. Esperá unos minutos.'
    case 501: return 'Esta función todavía no está disponible. La estamos terminando.'
    case 502: case 503: case 504: return 'Este servicio no está disponible en este momento. Probá de nuevo en unos minutos.'
    case 0: return 'No hay conexión. Revisá tu red y probá de nuevo.'
    default: return 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.'
  }
}

export function mensajeDeTiempoAgotado(escritura: boolean): string {
  return escritura
    ? 'La respuesta tardó demasiado y no sabemos si quedó registrado. Revisá antes de repetir: si lo repetís igual, no se duplica.'
    : 'La respuesta tardó demasiado. Probá de nuevo en un momento.'
}

/**
 * ¿Sirve «Volver a intentar» una lectura? No ante 403/404 (el rol no alcanza o no existe) ni 501 (todavía no está
 * implementado): repetir da lo mismo (R0-637 H8). Sí ante red, plazo, 409, 429 y 5xx.
 */
export const sirveReintentar = (e: Pick<ErrorTraducido, 'estado'>): boolean => ![403, 404, 501].includes(e.estado ?? -1)

/** ¿No sabemos si la escritura llegó? (sin red, plazo vencido, 5xx, o 409 `AP-CU00-*`: la clave ya está en uso). */
export function sinConfirmar(e: ErrorTraducido): boolean {
  return !!(e.sinConexion || e.tiempoAgotado || (e.estado ?? 0) === 0 || (e.estado ?? 0) >= 500 || (e.estado === 409 && e.codigo?.startsWith('AP-CU00-')))
}

/** Para las pruebas: lo mismo que entrega el interceptor a partir de un cuerpo de error del contrato. */
export function traducir(estado: number, cuerpo?: { codigo?: string; trazaId?: string; detalle?: Record<string, unknown> }): ErrorTraducido {
  return { mensaje: mensajeDe(cuerpo?.codigo, estado, cuerpo?.detalle), codigo: cuerpo?.codigo, estado, trazaId: cuerpo?.trazaId, detalle: cuerpo?.detalle, sinConexion: estado === 0 }
}
