import { desdeCuando } from '@aportaya/ui/fecha/fecha'
import { ERRORES_DE_LA_EMPRESA } from './errores-de-la-empresa'
import { ERRORES_DE_LOS_ENLACES } from './errores-de-los-enlaces'

/**
 * Traducción de `AP-CU<NN>-<nn>` a lenguaje humano. Un `403` responde «no tenés acceso»
 * y nada más: detallarlo confirma que el recurso existe.
 */
export type ErrorTraducido = { mensaje: string; /** `detalle.razon` del contrato: un código estable (nunca texto del servidor) con el que la pantalla elige su frase. */ razon?: string; /** `detalle.socioId`: el negocio por el que falta declarar. */ socioId?: string; /** `detalle.posicion`: cuál de una lista se rechazó. */ posicion?: number; trazaId?: string; codigo?: string; estado?: number; sinConexion?: boolean; tiempoAgotado?: boolean }

const CATALOGO: Readonly<Record<string, string>> = {
  ...ERRORES_DE_LA_EMPRESA,
  ...ERRORES_DE_LOS_ENLACES,
  // La clave de idempotencia (comun-web): ninguno de los dos dice que la operación haya fallado.
  'AP-CU00-01': 'Ya mandaste esta operación con otros datos y pudo haber quedado registrada. Revisá su estado antes de repetirla.',
  'AP-CU00-02': 'La operación todavía se está procesando. Esperá un momento y volvé a intentar: si la repetís igual, no se duplica.',
  // CU-01 flujo 4b · los controles del servidor al decidir un expediente (identidad.yaml).
  'AP-CU01-08': 'Ese expediente ya fue resuelto por otra persona. Actualizá la cola.',
  'AP-CU01-09': 'Faltan fotos. No se aprueba un expediente que no se puede mirar entero.',
  'AP-CU01-10': 'El documento no tiene fecha de vencimiento: no se puede comprobar que esté vigente.',
  'AP-CU01-11': 'El documento está vencido. No se aprueba con un documento vencido.',
  'AP-CU04-01': 'El correo, el teléfono o la contraseña no coinciden.',
  'AP-CU04-02': 'La cuenta está bloqueada por intentos fallidos. Esperá o pedí que la desbloqueen.',
  'AP-CU04-03': 'Ingresá el código de verificación para terminar de entrar.',
  // El backend usa el mismo código para un código equivocado y uno vencido (CU04Autenticar).
  'AP-CU04-04': 'Ese código no sirve: revisalo o pedí uno nuevo.',
  'AP-CU04-05': 'Demasiados intentos. Esperá unos minutos antes de volver a probar.',
  'AP-CU04-07': 'Tu cuenta no puede entrar con ese factor, o su correo no está comprobado. Pedí ayuda a quien administra los accesos.',
  'AP-CU04-06': 'Tu autenticador no está activo y no podés activarlo desde acá. Elegí «No puedo entrar» para pedir el cambio.',
  'AP-CU04-14': 'Te enviamos un código a tu correo para activar tu autenticador.',
  'AP-CU04-15': 'No pudimos enviarte el correo. Esperá un momento y volvé a intentar.',
  'AP-CU04-16': 'Hay mucha gente entrando a la vez. Esperá unos segundos y probá de nuevo.',
  'AP-CU30-07': 'Ese pedido ya se había enviado con otros datos. Actualizá la página y volvé a cargarlo.',
  'AP-CU30-08': 'Ese día ya tiene la cotización oficial: no hace falta cargarla.',
  'AP-CU30-09': 'Solo se puede cargar la de hoy, la de los últimos días o la de un día con operaciones esperando. Revisá la lista y probá de nuevo.',
  'AP-CU30-10': 'La pediste vos: la tiene que resolver otra persona de Tesorería.',
  'AP-CU30-11': 'Otra persona ya resolvió ese pedido. Actualizamos la lista.',
  'AP-CU30-12': 'Ese día ya tiene una cotización pedida o autorizada. Mirá la lista.',
  'AP-CU30-13': 'Falta explicar por qué ese valor es correcto, con al menos 10 caracteres. Hace falta cuando se aparta de la última oficial o no hay ninguna con qué compararlo.',
  // CU-68 · el servidor reutiliza 06, 08, 09 y 10 en operaciones distintas: el texto cubre los dos sentidos.
  // AP-CU34-01 habla del plazo y también del precio: una suba sin aviso, o por encima de lo avisado, tampoco entra.
  'AP-CU34-01': 'Todavía no se cumple el preaviso de este tarifario, o cobra más que el que rige o que lo que se avisó. Si falta el plazo, esperá a que venza; si sube un precio, se avisa como incremento.',
  'AP-CU34-02': 'Este tarifario ya no se puede poner en vigencia: no existe, ya está vigente o fue sustituido. Actualizá la lista.',
  'AP-CU34-03': 'Este tarifario no tiene expediente de cambio aprobado: no se puede poner en vigencia.',
  'AP-CU34-07': 'Ya rige una versión más nueva de este tarifario: no se vuelve a una anterior. Actualizá la lista.',
  'AP-CU34-08': 'A esta versión le falta la tarifa de una operación que hoy se cobra, o de algunos importes. Sigue rigiendo la anterior. Cargá lo que falta, aunque sea gratuito, y volvé a intentar.',
  'AP-CU34-09': 'Lo tiene que poner en vigencia otra persona: quien publicó un tarifario no puede ponerlo a regir.',
  'AP-CU68-01': 'La persona tiene una restricción vigente y no puede entrar a un grupo hasta que se levante.',
  'AP-CU68-02': 'La persona necesita elevar su nivel de verificación antes de entrar a este grupo.',
  'AP-CU68-03': 'La reputación de la persona todavía no alcanza para este grupo.',
  'AP-CU68-04': 'El grupo ya no tiene cupos libres. Revisá el estado del grupo antes de decidir.',
  'AP-CU68-05': 'No hay un criterio de emparejamiento vigente o el grupo concentra demasiado riesgo. Pedí a Cumplimiento que lo revise.',
  'AP-CU68-06': 'La solicitud cambió, ya fue resuelta o no tenés permiso para decidirla. Actualizá el expediente y revisá la última decisión.',
  'AP-CU68-07': 'La propuesta venció o ya no existe. Actualizá el expediente y pedí una propuesta nueva al administrador.',
  'AP-CU68-08': 'No encontramos esa solicitud o tu rol no puede hacer esta operación. Revisá el identificador y tus permisos.',
  'AP-CU68-09': 'Esa solicitud ya fue resuelta, o la clave de la operación pertenece a otra decisión. Actualizá el expediente antes de repetir.',
  'AP-CU68-10': 'Falta el motivo de la decisión, o el grupo no tiene exactamente un administrador vigente. Completá el motivo y revisá el grupo.',
  'AP-CU68-11': 'La persona que quedaría como administradora no es participante activa del grupo. Elegí a otra.',
  'AP-CU68-12': 'Esa persona ya es la administradora del grupo: no hay nada que sustituir.',
  'AP-CU68-13': 'Quien decide la sustitución no puede ser quien queda como administrador. Lo tiene que resolver otra persona.',
  'AP-CU68-14': 'La persona elegida no está habilitada como organizadora. Habilitala antes de designarla.',
  'AP-CU68-15': 'Este grupo exige admisión humana: la decisión del organizador es una propuesta y la resuelve backoffice.',
  'AP-CU90-03': 'La postulación no existe o ya fue resuelta. Actualizá el expediente y revisá la última decisión.',
  'AP-CU90-04': 'No podés resolver tu propia postulación. La tiene que decidir otra persona.',
  'AP-CU90-05': 'La persona todavía no cumple los requisitos obligatorios para ser organizadora. Revisá lo que falta antes de aprobar.',
  'AP-CU90-07': 'Faltan datos de la decisión. Elegí el resultado y escribí el motivo.',
  'AP-CU90-08': 'La postulación cambió mientras la mirabas. Actualizá el expediente y revisá la última decisión antes de repetir.',
  'AP-CU69-05': 'Esa invitación ya no es válida.',
  // CU-15 · bajar el extracto de otra persona.
  'AP-CU15-02': 'No se puede emitir este extracto porque los saldos no coinciden. Ya quedó avisado para que lo revisen.',
  'AP-CU15-03': 'No se puede emitir el extracto de esa cuenta.',
  'AP-CU15-04': 'Revisá las fechas: hasta hoy, y como mucho un año.',
  'AP-CU15-05': 'El período no entra en un solo archivo. Pedilo por mes, o completo en planilla (CSV).',
  'AP-CU15-06': 'Falta elegir el motivo.',
  'AP-CU15-07': 'Ya se están preparando otros extractos. Probá de nuevo en unos segundos.',
  'AP-CU15-08': 'No pudimos obtener el nombre del titular, y un extracto no sale sin él. Probá de nuevo más tarde.',
  'AP-CU14-01': 'Esa transacción ya se devolvió o ya no se puede reversar. Actualizá la lista.',
  'AP-CU14-02': 'Este reverso lo pediste vos: lo tiene que autorizar otra persona.',
  'AP-CU14-05': 'Otra persona ya resolvió esta solicitud. Actualizá la lista.',
  'AP-CU14-06': 'El asiento de esa transacción ya tiene una corrección que no coincide. Contabilidad tiene que revisarlo antes.',
  'AP-CU14-07': 'Esa inversión ya se rescató. Primero se reversa el rescate.',
  'AP-CU14-08': 'Tenés parte en esta operación: la resuelve otra persona.',
  'AP-CU14-09': 'No pudimos comprobar si tenés parte en esta operación. No se movió nada; probá de nuevo en un momento.',
  'AP-CU14-10': 'Quien pidió este reverso tiene parte en la operación: la solicitud se cerró. Hay que pedirlo de nuevo.',
  'AP-CU14-11': 'Es de una compra ya entregada y no se reversa desde acá. Registrá el caso en Soporte. No se movió nada.',
  'AP-CU14-12': 'Los pagos con QR todavía no se reversan. No se movió nada.',
  'AP-CU14-13': 'Todavía no se puede reversar una cuota pagada con QR. Abrí un caso para Finanzas. No se movió nada.',
  'AP-CU19-03': 'Ese reembolso ya se resolvió. Actualizá la lista.',
  'AP-CU19-04': 'Este reembolso lo pediste vos: lo tiene que autorizar otra persona.',
  'AP-CU19-08': 'Contá por qué, con al menos 20 letras.',
  'AP-CU19-09': 'Esa cuota es tuya o la pagaste vos: el reembolso lo decide otra persona.',
  'AP-CU19-20': 'Este pago no salió de la billetera y todavía no se puede reembolsar desde acá. La cuota sigue pagada: abrí un caso para Finanzas.',
  'AP-CU33-01': 'Ese importe es más de lo que queda por devolver de la comisión.',
  'AP-CU33-03': 'La factura de esa comisión todavía no se envió: primero sale la factura y después la nota de crédito.',
  'AP-CU33-04': 'Esta devolución la pediste vos: la tiene que autorizar otra persona.',
  'AP-CU33-05': 'Esa devolución ya se resolvió. Actualizá la lista.',
  'AP-CU33-06': 'Esa comisión la pagaste vos: su devolución la resuelven otras personas.',
  'AP-CU33-07': 'Contá por qué, con al menos 20 letras.',
  'AP-CU07-03': 'La ley obliga a conservar esos datos: todavía no se pueden borrar.',
  'AP-CU07-04': 'Ya hay un pedido abierto por ese mismo derecho: se atiende ese.',
  'AP-CU07-05': 'Este pedido ya cambió o no existe. Mirá cómo quedó.',
  'AP-CU07-06': 'Tiene que hacerlo otra persona: no podés atender tu propio pedido ni confirmar un borrado que propusiste.',
  'AP-CU07-07': 'Ese resultado no corresponde a este pedido. Un borrado se cumple con dos firmas y la constancia de que se hizo.',
  'AP-CU07-08': 'Todavía no se puede aprobar un borrado. El pedido queda abierto: se puede contestar o rechazar.',
  'AP-CU07-09': 'Esa persona ya tiene un borrado registrado: no se puede aprobar otro.',
  'AP-CU52-03': 'Un reclamo favorable no se cierra sin registrar la reparación.',
  // Carril B · bandejas y acciones de los contratos de carril A (textos propuestos por cada lote; el código sale del YAML).
  'AP-CU11-14': 'No pudimos seguir la bandeja desde donde estaba. Volvé a la primera página.',
  'AP-CU52-05': 'Ese reclamo no existe. Actualizá la bandeja.',
  'AP-CU52-06': 'Este reclamo ya tiene otra respuesta registrada. Actualizá la bandeja.',
  'AP-CU52-07': 'No pudimos seguir la bandeja de reclamos desde donde estaba. Volvé a la primera página.',
  'AP-CU52-10': 'Esa devolución no corresponde a este reclamo. Tiene que ser de esta persona, por el mismo monto y ya autorizada.',
  'AP-CU52-11': 'No pudimos comprobar la devolución. El reclamo sigue abierto: probá de nuevo en un momento.',
  'AP-CU52-12': 'Esa tarea ya no está. Actualizá la bandeja.',
  'AP-CU52-13': 'No se puede: la tarea ya está resuelta, la tiene otra persona o todavía no la tomaste. Actualizá la bandeja.',
  'AP-CU52-14': 'Esa devolución la rechazaste vos: la tarea la atiende otra persona.',
  'AP-CU52-15': 'La nota necesita al menos 20 letras.',
  'AP-CU50-01': 'Todavía no hay cierres diarios para conciliar contra ese día.',
  'AP-CU50-03': 'Ese día ya tiene una conciliación de esta cuenta con otros saldos. Revisala antes de repetir.',
  'AP-CU50-04': 'No pudimos seguir el historial de conciliaciones. Volvé a la primera página.',
  'AP-CU50-05': 'La moneda elegida no es la de esa cuenta de custodia.',
  'AP-CU50-06': 'No encontramos esa cuenta de custodia. Revisá el identificador.',
  'AP-CU51-03': 'Quedan asientos sin confirmar con esa fecha. Confirmalos antes de cerrar el día.',
  'AP-CU51-05': 'No pudimos seguir el historial de cierres. Volvé a la primera página.',
  'AP-CU51-06': 'Ese día todavía no se puede cerrar. Se cierra desde las 00:05 del día siguiente.',
  'AP-CU51-07': 'El recaudo de ese día trae más de una moneda y el cierre no la registra. Escalalo a Contabilidad.',
  'AP-CU51-08': 'Aportes no informó el recaudo de ese día: no se cierra a ciegas. Probá de nuevo en un momento.',
  'AP-CU51-09': 'Los días se cierran en orden, sin saltear ninguno. Cerrá el que sigue al último cerrado.',
  'AP-CU14-04': 'No pudimos seguir el listado de reversos con ese filtro. Volvé a la primera página.',
  // CU-245 · cerrar una restitución.
  'AP-CU245-01': 'Ese reverso no existe o no dejó nada pendiente. Actualizá la lista.',
  'AP-CU245-02': 'Ya hay un paso esperando autorización, o el que querés resolver ya se resolvió. Actualizá la lista.',
  'AP-CU245-03': 'El importe no coincide con lo que falta. Actualizá la lista y revisalo.',
  'AP-CU245-04': 'Este paso lo tiene que resolver otra persona: vos lo registraste, o pediste o autorizaste el reverso.',
  'AP-CU245-05': 'Contabilidad todavía no definió con qué cuentas se registra. No se guardó nada.',
  'AP-CU245-06': 'Esa constancia ya respalda otro pago. Revisá el número.',
  'AP-CU245-07': 'Falta un dato o alguno no corresponde a lo que elegiste. Revisá el formulario.',
  'AP-CU245-08': 'Asumir la pérdida no está habilitado. No se guardó nada.',
  'AP-CU28-07': 'Ese filtro de desembolsos no es válido. Quitá los filtros y volvé a la primera página.',
  // CU-240 y CU-241 · tableros armados por la gente del backoffice.
  'AP-CU98-08': 'Ese período ya empezó: la meta se propone y se aprueba antes.',
  'AP-CU98-09': 'Ese indicador no está disponible para tu área.',
  'AP-CU98-10': 'Esa meta no existe o ya no la podés ver.',
  'AP-CU98-11': 'La propusiste vos: la tiene que aprobar otra persona.',
  'AP-CU98-12': 'Esa meta ya está aprobada y no cambia.',
  'AP-CU98-13': 'La propuesta cambió después de que la abriste. Revisala y volvé a aprobar.',
  'AP-CU240-01': 'Ese tablero ya no existe o dejó de compartirse con vos.',
  'AP-CU240-02': 'Hay indicadores repetidos, que ya no existen o que no podés ver. Sacalos para guardar.',
  'AP-CU240-03': 'El tablero cambió después de que lo abriste. Volvé a abrirlo; lo que armaste sigue acá.',
  'AP-CU240-04': 'Ya llegaste al máximo de tableros. Borrá alguno para guardar otro.',
  'AP-CU240-05': 'Solo quien armó el tablero puede cambiarlo. Podés hacer una copia.',
  'AP-CU241-01': 'Esa área no puede ver todos los indicadores del tablero. Sacá los que no ve o elegí otra.',
  // GU-C · cuenta del operador (`/cuenta/*`). Cada pantalla de `rutas/acceso` los mapea además a su campo.
  'AP-CU230-01': 'Ese caso no existe.',
  'AP-CU230-02': 'Este caso ya cambió. Cerrá y volvé a abrirlo para ver cómo está.',
  'AP-CU230-03': 'Vos explicaste este caso: lo tiene que revisar otra persona.',
  'AP-CU230-04': 'El último control todavía no da igual. El caso se cierra cuando la diferencia esté corregida.',
  'AP-CU230-05': 'No se pudo seguir la lista. Volvé a la primera página.',
  'AP-CU09-01': 'La clave actual no coincide. Revisala y probá de nuevo.',
  'AP-CU09-02': 'Esa clave no sirve: usá una más larga y que no contenga tu teléfono ni tu documento.',
  'AP-CU09-03': 'Esa clave ya la usaste antes. Elegí una distinta de las anteriores.',
  'AP-CU09-04': 'Este enlace ya no sirve: pudo vencer, haberse usado o no ser válido. Pedí una invitación nueva o recuperá tu acceso.',
  'AP-CU09-09': 'No podés decidir tu propia solicitud. La tiene que decidir otra persona con este mismo permiso.',
  'AP-CU09-11': 'Esa solicitud ya no existe. Actualizá la bandeja.',
  'AP-CU09-12': 'Esa solicitud ya fue decidida por otra persona. Actualizá la bandeja para ver cómo quedó.',
  'AP-CU09-13': 'Hay otra recuperación en curso o reciente. Por seguridad, la clave y el autenticador no se restablecen juntos: esperá a que pasen 72 horas.',
  // CU-197 · invitación del operador.
  'AP-CU08-17': 'Esta persona ya definió su clave. Si no puede entrar, tiene que pedir la recuperación desde el ingreso.',
  'AP-CU08-18': 'Ya se mandó una invitación hace poco o se llegó al máximo del día. Esperá antes de mandar otra.',
}

/** El código por correo no salió porque falta esperar: `detalle.desde` dice desde cuándo pedir otro. */
const FALTA_ESPERAR = new Set(['AP-CU04-15', 'AP-CU04-17'])

export function mensajeDe(codigo: string | undefined, estado: number, detalle?: Record<string, unknown>): string {
  const desde = codigo && FALTA_ESPERAR.has(codigo) ? desdeCuando(detalle?.['desde']) : null
  if (desde) return `Por ahora no podemos mandarte otro código. Volvé a pedirlo a partir del ${desde}.`
  if (codigo && CATALOGO[codigo]) return CATALOGO[codigo]
  switch (estado) {
    case 401: return 'Tu sesión venció. Volvé a ingresar.'
    case 403: return 'No tenés acceso a esto.'
    case 404: return 'No encontramos lo que buscabas.'
    case 409: return 'Esta operación ya se hizo o cambió mientras tanto. Revisá el estado antes de repetirla.'
    // El servicio no está levantado o no contesta: se dice que es del servicio y que se puede volver a probar.
    case 502: case 503: case 504: return 'Este servicio no está disponible en este momento. Probá de nuevo en unos minutos.'
    case 0: return 'No hay conexión. Te mostramos lo último que vimos; para operar hace falta señal.'
    default: return 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.'
  }
}

/**
 * Vencido el plazo de espera: para una escritura NO se sabe si llegó, y el texto lo dice.
 * «Si la repetís, no se duplica» solo se afirma si la petición llevó clave de idempotencia (F1.L6.M11).
 */
export function mensajeDeTiempoAgotado(escritura: boolean, conClave = false): string {
  if (!escritura) return 'La respuesta tardó demasiado. Probá de nuevo en un momento.'
  return conClave
    ? 'La respuesta tardó demasiado y no sabemos si la operación quedó registrada. Antes de repetirla, revisá su estado: si la repetís igual, no se duplica.'
    : 'La respuesta tardó demasiado y no sabemos si la operación quedó registrada. Antes de repetirla, revisá su estado: repetirla podría duplicarla.'
}
