/** P-25 · verificación de la cuenta destino por un operador: textos de la pantalla (sin datos de la cuenta ni del titular). */
export const textosCuentaDestino = {
  titulo: 'Verificar una cuenta destino',
  bajada:
    'Decidí si la cuenta bancaria donde un participante quiere cobrar es de esa persona. Una cuenta verificada no recibe plata hasta que termine el enfriamiento.',
  campos: {
    cuenta: 'La cuenta',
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
  otra: 'Volver a las cuentas por verificar',
  volver: 'Volver sin decidir',
  sinConexion: 'No hay conexión. Lo que escribiste se conserva; enviá cuando vuelva.',
  enviando: 'Registrando…',
  errores: {
    decision: 'Elegí si la cuenta es o no del titular.',
    motivo: 'Contá qué revisaste, entre 10 y 300 caracteres.',
    codigoFalta: 'Escribí el código de 6 dígitos de tu segundo factor. Si te llega por correo, pedilo primero.',
    codigoInvalido: 'El código ya no sirve para esta cuenta. Escribí uno nuevo.',
    noExiste: 'Esa cuenta ya no existe. Volvé a la lista.',
    titular: 'Quien es titular de la cuenta no puede verificarla. Pedile a otra persona del equipo que la revise.',
    sinSesionDeOperador: 'Esta decisión la toma un operador del portal. Volvé a ingresar con tu cuenta de operador.',
    quienRechazoNoRevisa: 'Rechazaste esta cuenta antes: la revisión la tiene que decidir otra persona del equipo.',
    yaDecidida: 'Esta cuenta ya tiene una decisión y no hay una revisión pedida. Volvé a la lista para ver las que faltan.',
    claveUsada: 'Este pedido ya se usó para otra decisión. Recargá la página y volvé a decidir.',
    ataduraLocal: 'No se pudo preparar la confirmación. Volvé a la lista y elegí la cuenta otra vez.',
    sinConfirmar: 'No pudimos confirmar si se registró. Volvé a intentar: si ya se había registrado, no se duplica.',
  },
  hecho: {
    VERIFICADA: (desde: string | null) => (desde ? `Cuenta verificada. Desde el ${desde} puede recibir un desembolso.` : 'Cuenta verificada.'),
    RECHAZADA: 'Cuenta rechazada. El titular puede pedir una revisión, que decidirá otra persona.',
    yaRegistrada: 'Esta decisión ya estaba registrada: no se duplicó.',
  },
} as const

/** CU-18 · la cola de cuentas destino. El titular y el número enmascarado llegan del servidor; acá no hay datos de nadie. */
export const textosCuentasPorVerificar = {
  titulo: 'Cuentas destino por verificar',
  bajada: 'Las cuentas bancarias donde los participantes quieren cobrar, primero la que más espera. Hasta que alguien la verifica, una cuenta no recibe plata.',
  ayudaBusqueda: 'Busca en esta página por titular, banco o últimos números.',
  vacio: 'No hay cuentas por verificar',
  explicacionVacio: 'Cuando un participante registre una cuenta para cobrar, o pida revisar una rechazada, aparece acá.',
  denegado: 'Verificar cuentas es de quien resuelve verificaciones de identidad. Si lo necesitás, pedí ese acceso.',
  columnas: { titularNombre: 'Titular', cuenta: 'Cuenta', entidadFinanciera: 'Banco y tipo', numeroEnmascarado: 'Número', enEsperaDesde: 'Espera desde', estado: 'Estado' },
  estados: { PENDIENTE: 'Por verificar', EN_REVISION: 'Pidió revisión' },
  tipos: { AHORRO: 'Caja de ahorro', CORRIENTE: 'Cuenta corriente', BILLETERA: 'Billetera' },
  sinFecha: 'Sin fecha registrada',
  decidir: 'Decidir',
  cuentaDe: (titular: string) => `la cuenta de ${titular}`,
  noPuede: { TITULAR: 'Es tu cuenta: la decide otra persona', LA_RECHAZO: 'La rechazaste vos: la revisa otra persona' },
} as const
