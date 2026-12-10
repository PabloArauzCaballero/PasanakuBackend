/** Los textos de la mesa de entrega: desde D35 las entregas corren solas y esta pantalla las explica, no las opera. */
export const textosEntregas = {
  titulo: 'Entregas',
  proposito:
    'Del pozo del turno al pago de quien cobra: el sistema mide el pozo cuando se cobra el turno, autoriza la entrega con las mismas barreras de dinero y ordena la transferencia interbancaria (ACH) a la cuenta verificada del beneficiario. La entrega queda entregada solo cuando el banco acredita el pago.',
  intro: 'Nadie fondea, autoriza ni emite a mano: esos pasos manuales se retiraron porque ya no tienen efecto.',
  pasosTitulo: 'Qué hace el sistema, en orden',
  pasos: [
    { titulo: 'Mide el pozo', texto: 'Cuando se cobra el turno, aportes confirma lo recaudado y, si falta plata, la entrega espera con el faltante como deuda.' },
    { titulo: 'Autoriza la entrega', texto: 'Con el pozo completo, el sistema autoriza si la cuenta del beneficiario está verificada y fuera del período de enfriamiento.' },
    { titulo: 'Ordena la transferencia', texto: 'Emite una sola orden de desembolso por transferencia interbancaria a esa cuenta. No hay efectivo ni cuentas de la empresa o del organizador.' },
    { titulo: 'Espera al banco', texto: 'La entrega se cierra cuando el banco acredita con un aviso firmado. Un aviso repetido no acredita dos veces; uno rechazado deja la entrega esperando una cuenta apta.' },
  ],
  queSePuedeHacer: 'Lo que sí podés hacer acá',
  seguimiento: 'Seguí cada orden, su estado y sus intentos en la bandeja de desembolsos.',
  irADesembolsos: 'Ver la bandeja de desembolsos',
  sinPermiso: 'Para ver la bandeja de desembolsos necesitás el permiso de entregas. Pedilo a quien administra los accesos.',
} as const
