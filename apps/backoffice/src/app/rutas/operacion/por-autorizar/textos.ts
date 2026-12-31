export type Impedimento = 'LA_PEDISTE' | 'TENES_PARTE' | 'COMPRA_ENTREGADA' | 'PAGO_CON_QR' | 'SIN_SOLICITANTE' | 'NO_QUEDA' | 'YA_DEVUELTA' | 'CUOTA_CON_QR' | 'CANAL_SIN_REEMBOLSO'

const MOTIVOS: Readonly<Record<string, string>> = {
  ANULACION: 'Anulación',
  CONTRACARGO: 'Contracargo',
  ERROR_OPERATIVO: 'Error operativo',
  ORDEN_AUTORIDAD: 'Orden de autoridad',
  ENTREGA_ANULADA: 'Entrega anulada',
  ERROR_DE_TARIFA: 'Error de tarifa',
  FALLA_DE_SERVICIO: 'Falla del servicio',
  RECLAMO_PROCEDENTE: 'Reclamo a favor de la persona',
  DESCARGO_ACEPTADO: 'Recargo de un descargo aceptado',
  DISPUTA: 'Disputa',
  DUPLICADO: 'Pago duplicado',
  ERROR_MONTO: 'Importe equivocado',
  GRUPO_CANCELADO: 'Grupo cancelado',
}

/** Lo propio de una clase; lo que falta usa el texto común de las devoluciones. */
export type TextosDeClase = {
  readonly titulo: string
  readonly explica: string
  readonly vacio: string
  readonly confirmar?: { readonly titulo: string; readonly texto: (que: string) => string }
  readonly alRechazar?: string
}

/** Lo que espera a una segunda persona (CU-14, CU-19, CU-33, CU-68, CU-99 y CU-123). */
export const textosPorAutorizar = {
  titulo: 'Esperan una segunda persona',
  proposito: 'Lo que una persona pidió y no ocurre hasta que otra lo autoriza. Autorizar no se deshace. Si no podés firmar algo, acá dice por qué y lo resuelve otra persona del cargo.',
  clases: {
    reversos: { titulo: 'Reversos', explica: 'Deshacen una transacción de la billetera.', vacio: 'No hay reversos esperando.', alRechazar: 'No se mueve plata. La transacción queda libre y se puede volver a pedir.' },
    comisiones: { titulo: 'Comisiones', explica: 'Devuelven una comisión cobrada y emiten su nota de crédito.', vacio: 'No hay comisiones por devolver.', alRechazar: 'No se devuelve plata ni sale nota de crédito. Es definitivo, pero se puede pedir otra. Si venía de un reclamo, a quien lo atiende le queda una tarea para verlo.' },
    reembolsos: { titulo: 'Reembolsos de cuotas', explica: 'Devuelven el pago de una cuota; la cuota vuelve a quedar pendiente por ese importe.', vacio: 'No hay reembolsos esperando.', alRechazar: 'No se devuelve plata y la cuota sigue como está. Es definitivo, pero se puede pedir otro.' },
    proveedores: {
      titulo: 'Proveedores de pago',
      explica: 'Empiezan a recibir cobros cuando los autoriza otra persona.',
      vacio: 'No hay proveedores esperando.',
      confirmar: { titulo: 'Activar el proveedor', texto: (que: string) => `«${que}» va a empezar a recibir cobros. Queda registrado con tu nombre.` },
      alRechazar: 'El proveedor no se activa y su código queda usado: para volver a pedirlo hay que darlo de alta con otro código.',
    },
    inversiones: {
      titulo: 'Inversiones',
      explica: 'Trabajos que normalmente corren solos y alguien pidió hacer a mano.',
      vacio: 'No hay trabajos de inversiones esperando.',
      confirmar: { titulo: 'Autorizar el trabajo', texto: (que: string) => `${que}: empieza ahora y queda registrado con tu nombre.` },
      alRechazar: 'No se hace nada. Si hace falta, se puede volver a pedir.',
    },
    administradores: {
      titulo: 'Administradores de grupos',
      explica: 'Cambian quién administra un grupo.',
      vacio: 'No hay cambios de administrador esperando.',
      confirmar: { titulo: 'Cambiar al administrador', texto: (que: string) => `El grupo «${que}» cambia de administrador ahora. Queda registrado con tu nombre.` },
      alRechazar: 'El grupo sigue con el mismo administrador. Se puede volver a pedir.',
    },
  } satisfies Record<string, TextosDeClase>,
  vacioExplica: 'Cuando alguien pida uno, aparece acá. Lo más viejo va primero.',
  errorTitulo: { reversos: 'No pudimos cargar los reversos.', comisiones: 'No pudimos cargar las comisiones.', reembolsos: 'No pudimos cargar los reembolsos.', proveedores: 'No pudimos cargar los proveedores.', inversiones: 'No pudimos cargar los trabajos de inversiones.', administradores: 'No pudimos cargar los cambios de administrador.' },
  motivos: MOTIVOS,
  sobre: { transaccion: 'Transacción', comision: 'Comisión', pago: 'Pago' },
  cifras: { cobrado: 'Se cobró', yaDevuelto: 'Ya se devolvió', queda: 'Queda por devolver', sinEsta: 'Queda por devolver, sin contar esta', pago: 'Importe del pago', otros: 'Otros reembolsos del mismo pago', conEste: 'Queda del pago después de este' },
  reclamo: {
    limite: 'Nació de un reclamo sin contestar. Hay que contestarlo antes del',
    contestado: 'Nació de un reclamo que ya se contestó. Su plazo era el',
    porVencer: 'Por vencer',
    vencido: 'Plazo vencido',
    enPlazo: 'En plazo',
    sinDato: 'Nació de un reclamo, pero no pudimos consultar su fecha límite.',
  },
  pidio: 'Lo pidió',
  vos: 'Vos',
  sinSolicitante: 'No quedó registrado',
  cuando: 'Pedido',
  antes: 'Hoy',
  despues: 'Si se autoriza',
  asiento: 'Ver el asiento que se va a registrar',
  sinAsiento: 'La transacción original no tiene asiento: no se registra ninguno.',
  tabla: { cuenta: 'Cuenta', debe: 'Debe', haber: 'Haber' },
  restitucion: 'Ya no hay saldo para devolverlo. Si autorizás, no se mueve plata: queda registrada una deuda.',
  impedimentos: {
    LA_PEDISTE: 'La pediste vos: la firma otra persona.',
    TENES_PARTE: 'Tenés parte en esta operación: la firma otra persona.',
    COMPRA_ENTREGADA: 'Es de una compra ya entregada: no se reversa desde acá. Rechazala y registrá el caso en Soporte.',
    PAGO_CON_QR: 'Los pagos con QR todavía no se reversan. Rechazala.',
    CUOTA_CON_QR: 'Todavía no se puede reversar una cuota pagada con QR. Rechazala y abrí un caso para Finanzas.',
    CANAL_SIN_REEMBOLSO: 'Este pago no salió de la billetera: todavía no se puede reembolsar. Rechazalo y abrí un caso para Finanzas.',
    SIN_SOLICITANTE: 'No quedó quién la pidió: no se puede autorizar.',
    YA_DEVUELTA: 'Ya se devolvió por otro lado, entera o en parte: no se puede autorizar. Rechazala.',
    NO_QUEDA: 'Este importe es más de lo que queda por devolver.',
  } satisfies Record<Impedimento, string>,
  autorizar: 'Autorizar',
  rechazar: 'Rechazar',
  retirar: 'Retirar mi pedido',
  confirmar: {
    titulo: 'Autorizar la devolución',
    texto: (importe: string) => `Vas a autorizar ${importe}. Queda registrado con tu nombre y no se puede deshacer.`,
    boton: 'Autorizar',
  },
  rechazo: { titulo: 'Rechazar la solicitud', boton: 'Rechazar', motivo: 'Por qué la rechazás', listo: 'Listo: quedó rechazado.', ayuda: 'Queda en el registro. Al menos 20 letras.', falta: 'Contá por qué, con al menos 20 letras.' },
  retiro: { titulo: 'Retirar mi pedido', boton: 'Retirar', motivo: 'Por qué lo retirás', listo: 'Listo: retiraste tu pedido.' },
  autorizado: 'Listo: quedó autorizado.',
  actualizar: 'Actualizar',
  mas: 'Ver más',
} as const
