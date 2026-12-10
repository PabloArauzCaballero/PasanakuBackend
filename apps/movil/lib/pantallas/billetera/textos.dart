/// Los textos del dominio billetera, en voz de marca. Un archivo por dominio: no hay
/// archivo global de textos (conflicto nº 3 de docs/planes/16).
abstract final class TextosBilletera {
  static const titulo = 'Tu billetera';
  static const disponible = 'Disponible';
  static const enPasanakus = 'En pasanakus';
  static const tusPasanakus = 'Tus pasanakus';
  // Checklist de activación de Inicio (H7.S2.M1): cada paso dice qué hacer, no qué falta.
  static const activacionIdentidad = 'Verificá tu identidad';
  static const activacionGrupo = 'Entrá a tu primer grupo';
  static const activacionRecarga = 'Recargá tu billetera';
  // Estados de una operación de dinero: dónde está, sin decir que ya pasó (regla 91.3).
  static const montoARecargar = 'Monto a recargar';
  static const montoARetirar = 'Monto a retirar';
  static const montoATransferir = 'Monto a transferir';
  // H6.S1.M4: contacto con avatar y hoja de confirmación con resumen.
  static const contactoVacio = 'Todavía no elegiste a quién';
  static const contactoGrupo = 'Grupo';
  static const contactoAlias = 'Alias';
  static const revisaAntesDeTransferir = 'Revisá antes de transferir';
  static const confirmarTransferencia = 'Confirmar transferencia';
  static const resumenVasATransferir = 'Vas a transferir';
  static const resumenA = 'A';
  static const resumenConcepto = 'Concepto';
  static const resumenAvisoTransferencia =
      'Se asienta en el acto y no se puede deshacer desde la app.';
  static const pasoPedida = 'Pedida';
  static const pasoConfirmaElBanco = 'Confirma el banco';
  static const pasoAcreditada = 'Acreditada';
  static const pasoInstruido = 'Instruido';
  static const pasoEnCamino = 'En camino al banco';
  static const pasoAcreditadoEnTuCuenta = 'En tu cuenta';
  // El título acompaña a la acción principal del vacío («Unirme a un grupo»): casi todo el que
  // llega lo hace porque alguien lo invitó.
  static const tituloSinPasanakus = 'Sumate a tu primer pasanaku';
  static const crearUnGrupo = 'Crear un grupo';
  static const entrarConEnlace = 'Entrar con un enlace o QR';
  static const verTodos = 'Ver todos';
  // Lleva al extracto, no a una lista completa: el enlace dice adónde va.
  static const todos = 'Ver extracto';
  static const sinPasanakus =
      'Todavía no estás en ningún pasanaku. Si te invitaron, entrá con su enlace o QR.';
  static const cargandoPasanakus = 'Cargando tus pasanakus';
  static const avisoFirmar = 'Te falta firmar el reglamento';
  static const avisoAtrasado = 'Tenés un aporte atrasado';
  static const avisoSuspendido = 'Tu participación está suspendida';
  static const verMisGrupos = 'Ver mis grupos';
  static const unirmeAUnGrupo = 'Unirme a un grupo';
  static String todoAlDia(int n) => '${estasEnGrupos(n)} · todo al día';

  /// R3-13: sin el estado de aporte de cada grupo, la línea no afirma «al día».
  static String estasEnGrupos(int n) =>
      n == 1 ? 'Estás en 1 grupo' : 'Estás en $n grupos';
  static const cargandoSaldo = 'Cargando tu saldo';
  static const buscandoBilletera = 'Buscando tu billetera';
  static const billeteraInactiva =
      'Tu billetera todavía no está activa. Cuando se active, tu saldo aparece acá.';
  static const revisarDeNuevo = 'Volver a revisar';
  static const saldoDisponible = 'Saldo disponible';
  static const saldoRetenido = 'Retenido';
  static const nadaTrabado = 'Nada trabado';
  // Sin nombre de banco: ninguna fuente del repositorio (docs/, contratos, semillas) dice en qué
  // entidad queda la cuenta de custodia —solo «una entidad supervisada por ASFI»—; el «Banco Unión»
  // venía de datos de ejemplo de la maqueta. Cuando producto confirme la entidad, se agrega acá.
  static const custodia = 'En custodia, separado del dinero de la empresa';

  static const verAportesPendientes = 'Ver aportes pendientes';
  static const movimientos = 'Movimientos';
  static const sinMovimientos =
      'Todavía no tenés movimientos. Tu primera recarga va a aparecer acá.';
  static const alCorteDe = 'Actualizado';
  static const cargandoMovimientos = 'Cargando movimientos';
  static const errorMovimientos =
      'No pudimos cargar tus movimientos. Probá de nuevo en un momento.';
  static const reintentar = 'Reintentar';
  static const recargar = 'Recargar';
  static const aportar = 'Aportar';
  static const retirar = 'Retirar';
  static const vales = 'Vales';
  static const valesNoDisponible =
      'Los vales de alianzas todavía no están disponibles en la app.';
  static const transferir = 'Transferir';
  static const extracto = 'Extracto';
  static const monto = 'Monto';
  // Recarga y retiro: el título dice dónde está la operación y el detalle, qué falta. Ninguno
  // dice que la plata ya llegó (regla 91.3); el aviso lo respaldan las plantillas aprobadas
  // RECARGA_ACREDITADA (sql/60_semillas/15-eventos-y-plantillas.sql).
  static const recargaPendiente = 'Tu recarga quedó en camino.';
  static const recargaPendienteDetalle =
      'Te avisamos cuando el banco la confirme.';
  // QR dinámico de la orden: la persona lo escanea desde la app de su banco. Mientras el banco no
  // confirma, la pantalla lo dice en presente; no promete la acreditación (regla 91.3).
  static const qrDeLaRecarga = 'Código QR para pagar tu recarga';
  static const esperandoAlBanco = 'Esperando la confirmación del banco';
  static const pagoSinConfirmar = 'El pago no se pudo confirmar';
  static const comoPagar = 'Cómo pagar';
  static const pasoAbriTuBanco = 'Abrí la app de tu banco.';
  static const pasoEscaneaElQr = 'Escaneá este QR y confirmá el pago.';
  static const pasoSubeTuSaldo = 'Tu saldo sube cuando el banco lo confirma.';
  static const saldoActual = 'Saldo actual';
  static const tuSaldoAhora = 'Tu saldo ahora';
  static const acreditado = 'Acreditado';
  static const volverALaBilletera = 'Volver a mi billetera';
  // QR de ambiente de prueba: no lo paga ningún banco; se simula el pago.
  static const qrDePrueba = 'QR de prueba';
  static const qrDePruebaDetalle =
      'Ningún banco puede pagarlo: «Simular pago» acredita como si el banco hubiera confirmado.';
  static const simularPago = 'Simular pago';
  static const tuSaldo = 'Tu saldo';
  static const recargaAcreditada = 'Tu recarga se acreditó.';
  static const recargaAcreditadaDetalle = 'Ya está en tu saldo disponible.';
  static const retiroInstruido = 'Tu retiro quedó instruido.';
  static const retiroInstruidoDetalle =
      'El saldo retenido se libera cuando el banco confirma el pago.';
  // Antes de enviar, lo mismo en futuro: qué pasa al tocar el botón (sin plazos).
  static const comoSigueLaRecarga = 'El saldo no cambia al instante';
  static const comoSigueLaRecargaDetalle =
      'Primero se crea la orden. La plata aparece en tu billetera cuando el banco confirma el pago.';
  static const comoSigueElRetiro = 'El monto queda retenido';
  static const comoSigueElRetiroDetalle =
      'Lo separamos de tu saldo disponible hasta que el banco confirme el pago a tu cuenta.';
  static const medioDePago = 'Cómo vas a pagar';
  static const montoAAcreditar = 'Monto a acreditar';
  static const montoNeto = 'Monto neto';
  static const costoDelRetiro = 'Costo del retiro';
  static const transferenciaHecha = 'Transferencia hecha';
  static const saldoDespues = 'Tu saldo después de transferir';
  static const tipoDeDestino = 'A quién le transferís';
  static const aliasDeQuienRecibe = 'Alias de quien recibe';
  static const grupoQueRecibe = 'Identificador del grupo';
  static const cuentaDestino = 'Cuenta de destino';
  // H6.S1.M3: la cuenta enmascarada y el enfriamiento (regla 91.3.3).
  static const cuentaVerificada = 'Verificada';
  static const cuentaPendiente = 'Pendiente de verificación';
  static const cuentaRechazada = 'Rechazada';
  static const cuentaVencida = 'Verificación vencida';
  static const cuentaEnEnfriamiento = 'Tu cuenta está en espera de seguridad';
  static const cuentaEnEnfriamientoDetalle =
      'Después de registrar o cambiar la cuenta esperamos un tiempo antes de enviarle plata. Si pedís el retiro ahora, lo vamos a rechazar.';
  static const cuentaDisponibleDesde = 'Disponible desde';
  static const motivoCuentaSinVerificar =
      'La cuenta de destino todavía no está verificada.';
  static const alias = 'Alias';
  static const concepto = 'Concepto';
  static const enviarConMfa = 'Confirmar con tu segundo factor';
  static const factorMfa = 'Código de tu segundo factor';
  static const motivoRecarga = 'Escribí cuánto querés recargar.';
  static String? motivoTransferencia({
    required bool hayMonto,
    required bool hayDestino,
    required bool hayConcepto,
  }) => !hayMonto
      ? 'Escribí cuánto querés transferir.'
      : !hayDestino
      ? 'Indicá a quién le transferís.'
      : !hayConcepto
      ? 'Escribí un concepto.'
      : null;
  static const ayudaCuentaDestino = 'La cuenta donde vas a recibir la plata.';
  static String? motivoRetiro({
    required bool hayMonto,
    required bool hayCuenta,
  }) => !hayMonto
      ? 'Escribí cuánto querés retirar.'
      : !hayCuenta
      ? 'Indicá la cuenta de destino.'
      : null;

  // Segundo factor del retiro (dec11 lote8): el código se pide DESPUÉS de abrir el desafío ligado a este retiro.
  static const tituloSegundoFactor = 'Confirmá este retiro';
  static const abriendoSegundoFactor = 'Preparando tu código…';
  static const explicacionCodigoApp =
      'Abrí tu app de autenticación y escribí el código de 6 números que muestra ahora.';
  static const explicacionCodigoMensaje =
      'Te mandamos un código de 6 números. Escribilo para confirmar este retiro.';
  static const explicacionCodigoGenerica =
      'Escribí el código de 6 números de tu segundo factor para confirmar este retiro.';
  static const confirmarYRetirar = 'Confirmar y retirar';
  static const verificandoElCodigo = 'Verificando tu código…';
  static const reintentarRetiro = 'Reintentar el retiro';
  static const reintentarRetiroDetalle =
      'Tu código ya se verificó, pero no sabemos si el retiro llegó. Reintentá: no se repite aunque ya se haya enviado.';
  static const cambiarMontoOCuenta = 'Cambiar monto o cuenta';
  static const reenviarCodigo = 'Reenviar código';
  static String reenviarEn(int segundos) =>
      'Podés pedir otro código en $segundos s';
  static String venceEn(int segundos) {
    final m = segundos ~/ 60;
    final s = (segundos % 60).toString().padLeft(2, '0');
    return 'El código vence en $m:$s';
  }

  static const codigoVencido =
      'El código venció. Pedí uno nuevo para seguir con el retiro.';
  static const pedirOtroCodigo = 'Pedir otro código';

  static const tituloCodigoIncorrecto = 'Ese código no es el correcto';
  static const detalleCodigoIncorrecto =
      'Cada código sirve para un solo intento. Pedí uno nuevo y revisá que sea el de tu segundo factor.';
  static const tituloCodigoAgotado = 'Ese código ya no sirve';
  static const detalleCodigoAgotado =
      'Ya se usó o venció. Pedí uno nuevo; tu monto y tu cuenta se mantienen.';
  static const tituloDemasiadosIntentos = 'Demasiados intentos';
  static const detalleDemasiadosIntentos =
      'Por seguridad, esperá unos minutos antes de pedir otro código.';
  static const tituloSinConexionCodigo = 'Sin conexión';
  static const detalleSinConexionCodigo =
      'No pudimos confirmar tu código. Cuando vuelva la señal, probá de nuevo; si no avanza, pedí un código nuevo.';
  static const tituloSinFactor = 'Todavía no activaste tu segundo factor';
  static const detalleSinFactor =
      'Para retirar plata necesitamos confirmar que sos vos. Activalo y volvé: tu monto no se pierde.';
  static const activarSegundoFactor = 'Activar mi segundo factor';
  static const tituloFactorEnEspera = 'Tu segundo factor se activó hace poco';
  static const detalleFactorEnEspera =
      'Por seguridad, los retiros se habilitan pasado un plazo después de cambiar tu segundo factor. Probá más tarde.';
  static const tituloNoSePudoConfirmar = 'No pudimos confirmar tu código';
  static const detalleNoSePudoConfirmar =
      'Probá de nuevo en un momento. Si sigue igual, escribinos desde Ayuda.';

  static const desde = 'Desde';
  static const hasta = 'Hasta';
  static const generarExtracto = 'Generar extracto';
  static const sinExtracto = 'Todavía no generaste ningún extracto.';
  static const elegiUnPeriodo = 'Elegí un período';
  static const sinExtractoDetalle =
      'Elegí las fechas y te mostramos tu saldo al cierre, cada movimiento y un certificado de saldo para compartir.';
  static const generandoExtracto = 'Generando tu extracto';
  static const sinMovimientosEnElPeriodo =
      'No tuviste movimientos en esas fechas. Probá con otro período.';
  static const elegirOtroPeriodo = 'Elegir otro período';
  static const periodo = 'Período';
  static const filtroTodos = 'Todos';
  static const filtroEntradas = 'Entradas';
  static const filtroSalidas = 'Salidas';
  static const detalleDelPeriodo = 'Detalle del período';
  static const sinMovimientosConEseFiltro =
      'No hay movimientos de este tipo en el período. Probá con «Todos».';
  static const lecturaCorta =
      'Mostramos tus últimos 100 movimientos; los más viejos del período pueden no aparecer.';
  static const compartirCertificado = 'Compartir certificado de saldo';
  static const noSePudoCompartir =
      'No pudimos abrir otra app para compartirlo.';
  static String certificado(String periodo, String moneda, String saldo) =>
      'Certificado de saldo AportaYa\nPeríodo: $periodo\nSaldo al cierre: $moneda $saldo';
  static const saldoFinalDelPeriodo = 'Saldo al cierre del período';
  static const movimientosDelPeriodo = 'Movimientos en el período';
}
