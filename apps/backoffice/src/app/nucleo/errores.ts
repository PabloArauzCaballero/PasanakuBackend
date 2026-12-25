/**
 * Traducción de `AP-CU<NN>-<nn>` a lenguaje humano. Un `403` responde «no tenés acceso»
 * y nada más: detallarlo confirma que el recurso existe.
 */
export type ErrorTraducido = { mensaje: string; trazaId?: string; codigo?: string; estado?: number; sinConexion?: boolean; tiempoAgotado?: boolean }

const CATALOGO: Readonly<Record<string, string>> = {
  // CU-01 flujo 4b · los controles del servidor al decidir un expediente
  // (identidad.yaml, POST /identidad/verificaciones/{id}/decision).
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
  // CU-68 · admisión y sustitución de administrador. Algunos números los reutilizan operaciones distintas del
  // servidor (06, 08, 09 y 10): el texto cubre ambos sentidos y dice qué hacer en cada uno.
  'AP-CU34-01': 'Todavía no se cumple el preaviso de este tarifario. Podrás ponerlo en vigencia cuando venza.',
  'AP-CU34-02': 'Este tarifario ya no se puede poner en vigencia: no existe, ya está vigente o fue sustituido. Actualizá la lista.',
  'AP-CU34-03': 'Este tarifario no tiene expediente de cambio aprobado: no se puede poner en vigencia.',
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
  'AP-CU33-01': 'Ese importe es más de lo que queda por devolver de la comisión.',
  'AP-CU33-03': 'La factura de esa comisión todavía no se envió: primero sale la factura y después la nota de crédito.',
  'AP-CU33-04': 'Esta devolución la pediste vos: la tiene que autorizar otra persona.',
  'AP-CU33-05': 'Esa devolución ya se resolvió. Actualizá la lista.',
  'AP-CU33-06': 'Esa comisión la pagaste vos: su devolución la resuelven otras personas.',
  'AP-CU33-07': 'Contá por qué, con al menos 20 letras.',
  'AP-CU52-03': 'Un reclamo favorable no se cierra sin registrar la reparación.',
  // Carril B · bandejas y acciones de los contratos de carril A (textos propuestos por cada lote; el código sale del YAML).
  'AP-CU11-14': 'No pudimos seguir la bandeja desde donde estaba. Volvé a la primera página.',
  'AP-CU52-05': 'Ese reclamo no existe. Actualizá la bandeja.',
  'AP-CU52-06': 'Este reclamo ya tiene otra respuesta registrada. Actualizá la bandeja.',
  'AP-CU52-07': 'No pudimos seguir la bandeja de reclamos desde donde estaba. Volvé a la primera página.',
  'AP-CU50-01': 'Todavía no hay cierres diarios para conciliar contra ese día.',
  'AP-CU50-03': 'Ese día ya tiene una conciliación de esta cuenta con otros saldos. Revisala antes de repetir.',
  'AP-CU50-04': 'No pudimos seguir el historial de conciliaciones. Volvé a la primera página.',
  'AP-CU50-05': 'La moneda elegida no es la de esa cuenta de custodia.',
  'AP-CU50-06': 'No encontramos esa cuenta de custodia. Revisá el identificador.',
  'AP-CU51-03': 'Quedan asientos sin confirmar con esa fecha. Confirmalos antes de cerrar el día.',
  'AP-CU51-05': 'No pudimos seguir el historial de cierres. Volvé a la primera página.',
  'AP-CU51-06': 'Ese día todavía no terminó en La Paz. Solo se cierran días pasados.',
  'AP-CU51-07': 'El recaudo de ese día trae más de una moneda y el cierre no la registra. Escalalo a Contabilidad.',
  'AP-CU51-08': 'Aportes no informó el recaudo de ese día: no se cierra a ciegas. Probá de nuevo en un momento.',
  'AP-CU14-04': 'No pudimos seguir el listado de reversos con ese filtro. Volvé a la primera página.',
  'AP-CU28-07': 'Ese filtro de desembolsos no es válido. Quitá los filtros y volvé a la primera página.',
  'AP-CU100-04': 'Hoy no cae dentro de ningún período contable: no hay un ejercicio abierto para este año.',
  'AP-CU100-05': 'Ese ejercicio fiscal no existe. Elegí uno de la lista.',
  'AP-CU100-06': 'No pudimos leer el libro contable, así que el mes no se cerró. Probá de nuevo en unos minutos.',
  'AP-CU100-07': 'El mes tiene asientos en más de una moneda y no se puede cerrar con un solo total.',
  'AP-CU100-11': 'El mes todavía no terminó. Se cierra a partir del primer día del mes siguiente.',
  'AP-CU100-09': 'Otra persona pidió este cierre al mismo tiempo. Actualizá la pantalla para ver cómo quedó el mes.',
  'AP-CU100-10': 'Hay asientos de este año que no caen en ningún período. Abrí el período que falta y volvé a cerrar.',
  'AP-CU101-05': 'El presupuesto lo aprueba otra persona que quien lo creó o le agregó partidas. Si es viejo, antes alguien lo tiene que reconfirmar.',
  'AP-CU101-04': 'El filtro de la lista no es válido. Quitá el filtro y volvé a intentar.',
  'AP-CU102-01': 'A ese proveedor no se le puede comprar: está bloqueado, inactivo o es solo cliente.',
  'AP-CU102-02': 'Ese documento ya está registrado como cliente. Pedile a Contabilidad que lo revise.',
  'AP-CU102-08': 'Ya hay una orden de compra con ese número.',
  'AP-CU102-04': 'El filtro de la lista no es válido. Quitá el filtro y volvé a intentar.',
  'AP-CU102-05': 'La orden la aprueba otra persona que quien la creó. Si es una orden vieja, antes alguien la tiene que reconfirmar en «Por reconfirmar».',
  'AP-CU102-06': 'Por ahora las compras se cargan solo en bolivianos, con hasta dos decimales.',
  'AP-CU102-07': 'No lo podés reconfirmar: ya tiene responsable, o vos ya aprobaste o pagaste con ese documento.',
  'AP-CU103-02': 'Esta factura la tiene que pagar otra persona, y tiene que estar aprobada.',
  'AP-CU103-03': 'Ese proveedor ya tiene cargada una factura con ese número, o ya no admite facturas. Buscala en «Facturas de proveedor».',
  'AP-CU103-04': 'El monto supera lo que queda. Actualizá la lista: otra persona pudo cargar o pagar antes.',
  'AP-CU103-06': 'El filtro de la lista no es válido. Quitá el filtro y volvé a intentar.',
  'AP-CU103-07': 'El pago va en la misma moneda que la factura.',
  'AP-CU103-08': 'Esta factura la aprueba otra persona, y una sola vez. Actualizá la lista para ver cómo está.',
  'AP-CU103-09': 'Revisá el número del comprobante: falta o ya respalda otro pago. No se paga en efectivo.',
  'AP-CU103-10': 'Por ahora las compras se cargan solo en bolivianos, con hasta dos decimales.',
  'AP-CU103-11': 'No consta quién cargó esta compra. Otra persona la tiene que reconfirmar en «Por reconfirmar».',
  'AP-CU103-12': 'El mes de esta factura ya cerró y no hay otro abierto donde asentarla. Pedile a Contabilidad que abra un período.',
  'AP-CU210-01': 'Ese documento no existe o ya estaba anulado.',
  'AP-CU210-02': 'Ese documento ya tiene una anulación pedida o confirmada.',
  'AP-CU210-03': 'Tiene pagos o cobros registrados. Anulalos primero: un pago, desde «Pagos» en su factura; un cobro, desde «Cobros» en su cuenta.',
  'AP-CU210-04': 'La tiene que confirmar otra persona: no quien la pidió, ni quien cargó, pagó o cobró ese documento.',
  'AP-CU210-05': 'Falta el motivo. En un pago o un cobro, decí también si el dinero volvió, con su número, o si nunca se movió.',
  'AP-CU210-10': 'Ese número de devolución ya respalda otra anulación. Revisalo en el comprobante del banco.',
  'AP-CU210-11': 'No consta quién cargó la factura, abrió la cuenta o registró el cobro. Reconfirmá la factura o la cuenta en Compras, «Por reconfirmar». Un cobro de antes sin autor todavía no se anula.',
  'AP-CU210-06': 'Otra persona ya respondió esa anulación. La lista ya está al día.',
  'AP-CU210-07': 'El documento está anulado o tiene una anulación pedida.',
  'AP-CU210-08': 'Solo se vuelve a cargar una factura que esté anulada.',
  'AP-CU104-04': 'El filtro de la lista no es válido. Quitá el filtro y volvé a intentar.',
  'AP-CU104-05': 'El cobro lo registra otra persona que quien abrió la cuenta. Si no consta quién la abrió, primero hay que reconfirmarla en Compras, «Por reconfirmar».',
  'AP-CU104-07': 'Esa factura de publicidad ya tiene su cuenta por cobrar. Buscala en la lista de cobros.',
  'AP-CU104-08': 'La cuenta no coincide con su factura de publicidad. Revisá la factura, el importe y la moneda.',
  'AP-CU105-04': 'El filtro de la lista no es válido. Quitá el filtro y volvé a intentar.',
  'AP-CU110-04': 'El filtro de la lista no es válido. Quitá el filtro y volvé a intentar.',
  'AP-CU111-04': 'El filtro de la lista no es válido. Quitá el filtro y volvé a intentar.',
  'AP-CU113-04': 'El anunciante llegó a su límite de gasto del mes.',
  'AP-CU111-05': 'La campaña está en una moneda distinta a la de su cuenta publicitaria. Tiene que ir en la misma.',
  'AP-CU112-04': 'El filtro de la lista no es válido. Quitá el filtro y volvé a intentar.',
  'AP-CU112-01': 'Esta pieza ya fue revisada por otra persona. Actualizá la cola.',
  'AP-CU112-02': 'El rechazo exige un motivo escrito.',
  'AP-CU112-03': 'Quien subió esta pieza no puede moderarla. La tiene que revisar otra persona.',
  'AP-CU114-04': 'Ese mes todavía no terminó. Se factura cuando cierra, para no dejar consumo sin cobrar.',
  'AP-CU114-05': 'Ese mes no existe. Revisá el período.',
  'AP-CU114-06': 'Hay consumo en otra moneda que la de la cuenta. No se puede facturar junto: avisale a Contabilidad.',
  'AP-CU114-07': 'La cuenta por cobrar se abre sola al emitir la factura. No hace falta indicarla.',
  'AP-CU114-08': 'Ese comprobante fiscal ya se usó en otra factura. Indicá el que corresponde a este mes.',
  'AP-CU114-09': 'El comprobante fiscal no corresponde a esta factura. Revisá su importe, su moneda y que no esté anulado.',
  'AP-CU130-01': 'Otra persona guardó esta ficha antes que vos. Recargá la página para ver lo último; tu borrador sigue acá.',
  'AP-CU130-02': 'Esa tabla ya no está en el catálogo de datos. Volvé a la lista y buscala de nuevo.',
  'AP-CU130-03': 'Esa política de retención ya no existe. Elegí otra de la lista.',
  'AP-CU131-01': 'Esa columna ya no está en el catálogo de datos. Recargá la ficha de la tabla.',
  'AP-CU131-02': 'Para rechazar una columna hay que decir por qué.',
  'AP-CU131-03': 'Otra persona revisó esta columna antes que vos. Recargá la ficha para ver su decisión; lo que escribiste sigue acá.',
  'AP-CU132-01': 'Ese parámetro o versión no existe en el catálogo. Actualizá la pantalla y revisá el código.',
  'AP-CU132-02': 'La propuesta no coincide con la unidad, nivel o moneda del parámetro. Revisá los campos señalados.',
  'AP-CU132-03': 'La aprobación tiene que hacerla otra persona desde su propia sesión.',
  'AP-CU132-04': 'Otra persona ya resolvió esta propuesta. Actualizá el catálogo y revisá el historial.',
  'AP-CU132-05': 'La clave de esta propuesta ya se usó con otros datos. No repitas el envío; revisá el estado del parámetro.',
  // GU-C · cuenta del operador (`/cuenta/*`). Cada pantalla de `rutas/acceso` los mapea además a su campo.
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

export function mensajeDe(codigo: string | undefined, estado: number): string {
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
