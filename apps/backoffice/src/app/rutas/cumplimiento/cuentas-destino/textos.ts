/** P-25 · verificación de la cuenta destino por un operador: textos de la pantalla (sin datos de la cuenta ni del titular). */
export const textosCuentaDestino = {
  titulo: 'Verificar una cuenta destino',
  bajada:
    'Decidí si la cuenta bancaria donde un participante quiere cobrar es de esa persona. Una cuenta verificada no recibe plata hasta que termine el enfriamiento.',
  sinListado:
    'Todavía no hay una lista de cuentas por verificar: escribí el identificador de la cuenta que llegó en el aviso o en la mesa de entrega.',
  campos: {
    cuentaId: 'Identificador de la cuenta',
    cuentaIdAyuda: 'Es un código largo con guiones (por ejemplo, el que figura en la orden de la mesa de entrega).',
    decision: 'Decisión',
    verificada: 'Es del titular: verificar',
    rechazada: 'No es del titular: rechazar',
    motivo: 'Qué revisaste para decidir',
    motivoAyuda: 'Queda en la auditoría. Entre 10 y 300 caracteres. No escribas el número de la cuenta ni datos del titular.',
  },
  confirmar: { VERIFICADA: 'Verificar cuenta', RECHAZADA: 'Rechazar cuenta' },
  pregunta: { VERIFICADA: '¿Verificar esta cuenta?', RECHAZADA: '¿Rechazar esta cuenta?' },
  confirmacion: {
    VERIFICADA: 'La cuenta queda verificada y podrá recibir desembolsos cuando termine el enfriamiento. La decisión no se puede editar.',
    RECHAZADA: 'La cuenta queda rechazada y no recibe desembolsos. El titular puede pedir una revisión, que decide otra persona.',
    cancelar: 'Seguir revisando',
  },
  codigoAyuda: 'La firma queda atada a esta cuenta: no sirve para otra.',
  reintentar: 'Volver a intentar',
  otra: 'Decidir otra cuenta',
  sinConexion: 'No hay conexión. Lo que escribiste se conserva; enviá cuando vuelva.',
  enviando: 'Registrando…',
  errores: {
    cuentaId: 'Escribí el identificador completo de la cuenta: 36 caracteres, letras, números y guiones.',
    decision: 'Elegí si la cuenta es o no del titular.',
    motivo: 'Contá qué revisaste, entre 10 y 300 caracteres.',
    codigoFalta: 'Escribí el código de 6 dígitos de tu segundo factor. Si te llega por correo, pedilo primero.',
    codigoInvalido: 'El código ya no sirve para esta cuenta. Escribí uno nuevo.',
    noExiste: 'No encontramos esa cuenta. Revisá el identificador.',
    titular: 'Quien es titular de la cuenta no puede verificarla. Pedile a otra persona del equipo que la revise.',
    sinSesionDeOperador: 'Esta decisión la toma un operador del portal. Volvé a ingresar con tu cuenta de operador.',
    quienRechazoNoRevisa: 'Rechazaste esta cuenta antes: la revisión la tiene que decidir otra persona del equipo.',
    yaDecidida: 'Esta cuenta ya tiene una decisión y no hay una revisión pedida. Recargá para ver su estado.',
    claveUsada: 'Este pedido ya se usó para otra decisión. Recargá la página y volvé a decidir.',
    ataduraLocal: 'No se pudo preparar la confirmación. Revisá el identificador de la cuenta y volvé a intentarlo.',
    sinConfirmar: 'No pudimos confirmar si se registró. Volvé a intentar: si ya se había registrado, no se duplica.',
  },
  hecho: {
    VERIFICADA: (desde: string | null) => (desde ? `Cuenta verificada. Desde el ${desde} puede recibir un desembolso.` : 'Cuenta verificada.'),
    RECHAZADA: 'Cuenta rechazada. El titular puede pedir una revisión, que decidirá otra persona.',
    yaRegistrada: 'Esta decisión ya estaba registrada: no se duplicó.',
  },
} as const
