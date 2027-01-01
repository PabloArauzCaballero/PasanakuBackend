import type { ExplicacionDeModulo } from './tipos'

/**
 * Explicaciones para el módulo Operación y Admisiones de AportaYa.
 * Aplica principios de marketing de confianza, psicología del comportamiento,
 * Jobs to Be Done y máxima claridad para usuarios y operadores.
 */
export const moduloOperacionExplicacion: ExplicacionDeModulo = {
  modulo: 'Operación',
  prefijos: ['/operacion', '/admisiones'],
  sistemas:
    'Gobierna los procesos críticos de dinero y transaccionalidad: depósitos por QR, retiros bancarios, entrega de fondos colectivos, conciliación bancaria y reversos. Todas las operaciones financieras se registran con el principio contable de partida doble, claves de idempotencia y control de concurrencia pesimista (SELECT ... FOR UPDATE).',
  negocio:
    'Es el corazón operativo donde se cuida el dinero de las familias y amigos que ahorran en pasanaku. Su misión es que cada aporte llegue a tiempo, que cada persona que gana su turno cobre sin retrasos y que ninguna transacción sospechosa o duplicada se escape. Protege la confianza mutua, que es el valor más sagrado del ahorro comunitario.',
  vistas: {
    '/operacion': {
      sistemas:
        'Vista de coordinación operativa que agrega el estado de las órdenes en tránsito, solicitudes escaladas y alertas de custodia consumiendo endpoints del servicio de tesorería y billetera.',
      negocio:
        'Resumen de las tareas que el equipo de operaciones debe resolver hoy. Prioriza lo urgente: aclaraciones de pagos no reconocidos y grupos que necesitan asistencia para cerrar su ciclo con éxito.',
    },
    '/operacion/estado': {
      sistemas:
        'Visualiza el estado de la máquina de estados de los grupos de pasanaku: FORMACION -> SORTEO -> ACTIVO -> FINALIZADO (o DISUELTO). Verifica que cada transición cumpla las invariantes del contrato inteligente y que las firmas de compromiso criptográfico estén registradas.',
      negocio:
        'Muestra en qué etapa está cada grupo de pasanaku. Permite saber si un grupo ya completó sus miembros, si el sorteo de números se realizó de forma limpia y transparente, y si los turnos de entrega se están cumpliendo sin atrasos.',
    },
    '/operacion/pagos-sin-aplicar': {
      sistemas:
        'Lista los cobros confirmados que no se pudieron acreditar a una cuota (CU-173) o a un saldo (CU-174). Cada uno tiene su asiento contra «pagos por aplicar»; resolverlo exige una propuesta y la aprobación de otra persona, y deshace ese asiento con un contra-asiento. Suma los recargos por mora pagados cuyo descargo se aceptó (CU-25): se pide su reembolso (CU-19), que aprueba otra persona.',
      negocio:
        'Plata que entró de verdad y no llegó a su cuota o a su saldo: alguien pagó dos veces, pagó otro importe o superó un tope. Nadie la pierde de vista hasta que dos personas deciden qué hacer.',
    },
    '/operacion/reclamos': {
      sistemas:
        'Bandeja de atención de reclamos (CU-52) conectada al servicio de atención al cliente. Controla los plazos hábiles obligatorios establecidos por la normativa de protección al consumidor financiero. Si un reclamo no se atiende antes del vencimiento legal, se escala automáticamente.',
      negocio:
        'El canal de escucha y solución para los usuarios. Si alguien tuvo un problema con un depósito, no entendió un cobro o necesita ayuda con su grupo, aquí se atiende con amabilidad, rapidez y respeto, dejando constancia de cada paso hasta dejar al cliente 100% satisfecho.',
    },
    '/operacion/restricciones-de-cobranza': {
      sistemas:
        'Lista las restricciones vigentes que se pusieron por una deuda (CU-27, `GET /cobranza/restricciones`) y permite levantar una con motivo escrito. Verlas y levantarlas exige `COBRANZA_GESTIONAR`; queda quién, cuándo y por qué.',
      negocio:
        'Personas que hoy tienen limitada su participación por una deuda. Cobranza puede devolverles el acceso antes del vencimiento, explicando por qué.',
    },
    '/operacion/solicitudes-escaladas': {
      sistemas:
        'Solicitudes de ingreso PENDIENTES que el organizador no respondió en 48 horas (CU-68, `GET /grupos/solicitudes-escaladas`). Un trabajo programado les pone la fecha de escalamiento una sola vez; al resolverse salen de la lista. Verlas exige `SOLICITUD_INGRESO_VER`; decidirlas se hace en Admisiones.',
      negocio:
        'Personas que pidieron entrar a un grupo y llevan dos días sin respuesta de quien lo organiza. Aparece primero la que más espera, para que nadie quede olvidado. La decisión la toma quien trabaja en Admisiones.',
    },
    '/operacion/custodia': {
      sistemas:
        'Ejecución y consulta de la conciliación diaria de custodia (CU-50). Compara el saldo de la cuenta bancaria fiduciaria contra el total de dinero electrónico emitido en las billeteras. Registrar un extracto exige `CUSTODIA_CONCILIAR`, que no puede tener quien acredita recargas o paga, y bloquea retiros si existe desbalance mayor a cero.',
      negocio:
        'La prueba máxima de honestidad de AportaYa. Todos los días a primera hora, se compara el dinero que los usuarios tienen en su app contra el dinero que está en la cuenta protegida del banco. Si falta un solo peso, la plataforma frena desembolsos inmediatamente hasta encontrar el error.',
    },
    '/operacion/cotizacion-del-dolar': {
      sistemas:
        'Cotización del dólar para el control de umbrales (CU-30, CU-41, CU-42). Lee la oficial que `tarifas` descarga cada día y las cargas manuales (`GET /tarifas/cotizaciones-del-dolar`). Pedir y resolver exigen `TESORERIA_OPERAR` y dos personas distintas; una autorizada queda en el catálogo con fuente MANUAL y convive con la oficial, que es la que rige.',
      negocio:
        'Cuántos bolivianos vale un dólar para medir las operaciones. Casi siempre se carga sola con el valor del Banco Central. Si un día no llega, una persona de Tesorería la pide mostrando de dónde sale y otra la confirma: así nadie puede poner un número por su cuenta.',
    },
    '/operacion/cierres-diarios': {
      sistemas:
        'Cierre contable de la jornada (CU-51). Ejecuta el cuadre de todos los asientos de partida doble generados en las últimas 24 horas, congela la ventana transaccional y genera el snapshot inmutable de balances para auditoría. Exige rol `CONTABILIDAD`.',
      negocio:
        'El cierre de caja diario. Como en cualquier institución financiera seria, al finalizar el día se cierran los libros contables, se asegura que cada débito tenga su crédito exacto y se congela el registro para que nadie pueda alterar el pasado.',
    },
    '/operacion/por-autorizar': {
      sistemas:
        'Lo que espera la segunda firma (cuatro ojos): reversos (CU-14), devoluciones de comisión (CU-33) y reembolsos (CU-19) con `REVERSO_AUTORIZAR`; proveedores de pago (CU-99) con `PROVEEDOR_PAGO_REGISTRAR`; trabajos de inversiones (CU-123) con `INVERSIONES_PROCESAR`; y cambios de administrador (CU-68) con `GRUPO_ADMINISTRADOR_SUSTITUIR`. Quien pidió algo, o tiene parte, no lo autoriza y el servidor lo comprueba al firmar.',
      negocio:
        'Hay cosas que deciden siempre dos personas: una las pide y otra las autoriza. Acá está todo lo pedido, con su motivo, quién lo pidió y qué cambia si se autoriza.',
    },
    '/operacion/retiros-pendientes': {
      sistemas:
        'Órdenes de retiro de personas y de negocios en AUTORIZADA (sin enviar) o EN_PROCESO (en el banco), de la más antigua a la más nueva (CU-11 y CU-149, `GET /contabilidad/retiros-pendientes`). Exige `AUDITORIA_LEER`. No trae nombres, cuentas ni destino. Los de negocio que no salen solos los liberan dos personas con `TESORERIA_OPERAR`; liberar no paga.',
      negocio:
        'Plata que alguien pidió sacar y que todavía no le llegó. El que más espera aparece primero, y los que pasaron un día quedan marcados para que Tesorería pregunte qué los frena.',
    },
    '/operacion/reversos': {
      sistemas:
        'Historial de reversos y compensaciones de transferencias (CU-14). Muestra las transacciones que fueron canceladas por la pasarela de pagos, errores de digitación de cuenta destino o contracargos bancarios. Opera exclusivamente en modo solo lectura.',
      negocio:
        'Registro de pagos que tuvieron que devolverse. Si un banco rechazó una transferencia o un usuario pagó dos veces por error, aquí se comprueba que el dinero haya sido devuelto íntegramente a su legítimo dueño sin cobrar comisiones indebidas.',
    },
    '/operacion/reembolsos-por-devolver': {
      sistemas:
        'Reembolsos aprobados que el libro todavía no confirmó (CU-19), del más viejo al más nuevo: `GET /pagos/reembolsos/por-devolver` de aportes, por cursor. Son los que cuenta ALR-75. Solo lectura, con `TESORERIA_OPERAR` o `AUDITORIA_LEER`.',
      negocio:
        'Lo que ya aprobamos devolver y todavía no llegó a la persona, con los días que lleva esperando. Normalmente se vacía sola; lo que quede acá hay que revisarlo.',
    },
    '/operacion/repartos': {
      sistemas:
        'Pagos pendientes de grupos que terminaron y grupos que no cerraron en cero (CU-215). Lee `listarRepartosPorRevisar` y `listarCierresPorRevisar`; el pago lo hace un trabajo programado de `nucleo-financiero`, en orden y con su asiento. Solo lectura, con permiso `TESORERIA_OPERAR` y rastro de la consulta.',
      negocio:
        'Cuando un grupo termina, primero se completan las bolsas que salieron incompletas y después se devuelve lo que aportó quien se retiró sin cobrar. Acá se ve lo que todavía no salió y por qué: falta plata en el grupo o la persona no tiene billetera activa. Al resolverse el motivo, el pago sale solo. Más abajo están los grupos que esperan el asiento de una entrega y los que terminaron con plata que no es de nadie: esos los revisa una persona.',
    },
    '/operacion/entregas': {
      sistemas:
        'Entregas (CU-22 y CU-28). Desde D35 la saga `entrega-automatica` mide el pozo, autoriza la entrega y emite la orden de desembolso ACH por sistema; `POST /entregas/pozo-completo`, `POST /entregas/{id}/refondeo` y `POST /entregas/{id}/autorizacion` responden 410. La pantalla no escribe: explica el camino y remite a la bandeja de desembolsos.',
      negocio:
        'El momento en que el pozo del turno se le paga a quien le toca cobrar. Ya no hay pasos manuales: el sistema mide el pozo, autoriza y ordena la transferencia interbancaria a la cuenta verificada del beneficiario, y la entrega queda entregada cuando el banco acredita.',
    },
    '/operacion/entregas-detenidas': {
      sistemas:
        'Entregas automáticas que no avanzan solas (CU-22, `listarEntregasDetenidas`). Las FALLIDAS terminaron en un rechazo definitivo y las reabren dos personas distintas (`ENTREGA_EJECUTAR` pide, `ENTREGA_AUTORIZAR` confirma); las ATASCADAS llevan varios intentos y la saga las sigue probando. Reabrir no paga dos veces: la clave es una por período.',
      negocio:
        'Los pagos de turno que se trabaron. Acá se ve qué pasó con cada uno y, si hace falta, una persona pide volver a intentarlo y otra lo confirma. Quien ya cobró no cobra de nuevo.',
    },
    '/operacion/desembolsos': {
      sistemas:
        'Monitorea la cola de órdenes de pago hacia bancos y pasarelas QR (CU-28). Cada desembolso cuenta con un identificador único que impide transferir dos veces aunque la red bancaria sufra timeouts o microcortes.',
      negocio:
        'La entrega del dinero acumulado al participante que le toca cobrar su pasanaku en esa fecha. Permite verificar que el ganador reciba su fondo completo en su cuenta bancaria puntualmente y con su recibo de constancia.',
    },
    '/operacion/billetera/[cuentaId]': {
      sistemas:
        'Consulta de extracto y movimientos de una billetera de usuario bajo estricto permiso `BILLETERA_VER_TERCEROS`. La consulta deja una huella inmutable en la bitácora de auditoría registrando qué operador accedió y con qué motivo justificado.',
      negocio:
        'Visualización protegida de la billetera de un cliente para atender solicitudes de soporte técnico. Para proteger la privacidad del usuario, solo personal autorizado puede ingresar aquí y cada acceso queda grabado en la bitácora de seguridad.',
    },
    '/admisiones': {
      sistemas:
        'Bandeja de admisión de nuevos participantes y organizadores (CU-68). Consulta `solicitudes_ingreso` evaluando identidad, puntaje crediticio reputacional y capacidad de pago según el monto del ciclo de ahorro.',
      negocio:
        'La puerta de entrada a la comunidad de Pasanaku. Ayuda a formar grupos armoniosos donde todos los miembros sean personas cumplidoras y de confianza, garantizando que el ciclo de ahorro comience y termine sin sobresaltos ni abandonos.',
    },
    '/admisiones/[solicitudId]': {
      sistemas:
        'Detalle de postulación individual: coteja el documento de identidad escaneado, la prueba de vida biométrica, las referencias vecinales y las respuestas a las preguntas de compromiso. Permite dictar resolución fundada con causal de rechazo codificada.',
      negocio:
        'Evaluación profunda de la solicitud de un usuario. Aquí se revisa que sus documentos sean legítimos y que el grupo al que desea entrar sea adecuado para su capacidad de aporte, cuidando tanto a la persona como al grupo que la recibe.',
    },
  },
}
