/// Textos de retirar a la cuenta guardada (CU-11): costo antes de confirmar y seguimiento.
/// «Acreditado» solo se dice cuando el servidor lo confirma (regla 91.3).
abstract final class TextosDeRetiro {
  static const verCuantoRecibis = 'Ver cuánto recibís';
  static const retiras = 'Retirás';
  static const comision = 'Comisión';
  static const impuesto = 'Impuesto';
  static const sinCosto = 'Este retiro no tiene costo.';

  static const leyendoCuenta = 'Buscando tu cuenta';
  static const cuentaNoLeida = 'No pudimos leer tu cuenta';
  static const cuentaNoLeidaDetalle =
      'No se retiró nada. Revisá tu conexión y probá de nuevo.';
  static const sinCuenta = 'Decinos adónde te mandamos la plata';
  static const sinCuentaDetalle =
      'Registrá tu cuenta bancaria una sola vez. Es la misma donde cobrás tu turno.';
  static const registrarCuenta = 'Registrar mi cuenta';
  static const verMiCuenta = 'Ver mi cuenta';
  static const cambiarCuenta = 'Cambiar';
  static const enRevision = 'En revisión';

  static const motivoSinMonto = 'Escribí cuánto querés retirar.';
  static const motivoSinCuenta = 'Registrá tu cuenta para poder retirar.';
  static const motivoLeyendoCuenta = 'Estamos buscando tu cuenta.';
  static const motivoSinLeer = 'Falta leer tu cuenta.';
  static const motivoSinVerificar =
      'Tu cuenta todavía no está verificada. Tocá «Ver mi cuenta».';
  static const motivoEnEspera =
      'Tu cuenta está en espera de seguridad. Arriba ves desde cuándo podés retirar.';

  static const seguimiento = 'Tu retiro';
  static const buscandoRetiro = 'Buscando tu retiro';
  static const pasoSolicitado = 'Solicitado';
  static const pasoEnProceso = 'En proceso';
  static const pasoAcreditado = 'Acreditado';

  static const solicitado = 'Retiro solicitado';
  static const solicitadoDetalle =
      'Separamos el monto de tu saldo. Falta que salga hacia el banco.';
  static const enProceso = 'Tu retiro está en proceso';
  static const enProcesoDetalle =
      'El banco lo está procesando. Podés salir de acá: lo seguís desde Retirar.';
  static const acreditado = 'Retiro acreditado';
  static const acreditadoDetalle = 'El pago a tu cuenta quedó confirmado.';
  static const rechazado = 'El retiro no salió';
  static const rechazadoDetalle =
      'No se envió la plata. El monto volvió a tu saldo disponible.';
  static const devuelto = 'El retiro fue devuelto';
  static const devueltoDetalle =
      'El pago había salido y volvió. Fijate en tus movimientos.';
  static const desconocido = 'Estamos revisando tu retiro';
  static const desconocidoDetalle =
      'Todavía no sabemos en qué quedó. Actualizá en un momento.';

  static const recibis = 'Recibís';
  static const volvio = 'Volvió a tu saldo';
  static const montoDelRetiro = 'Monto del retiro';
  static String recibisEn(String importe, String cuenta) =>
      'Recibís $importe en $cuenta';
  static const costo = 'Costo del retiro';
  static const cuenta = 'Cuenta';
  static const fecha = 'Solicitado el';
  static const resuelto = 'Resuelto el';
  static const numero = 'Número de retiro';
  static const actualizar = 'Actualizar';
  static const volver = 'Volver a Inicio';
  static const noEncontrado = 'No encontramos ese retiro';
  static const noEncontradoDetalle =
      'Puede que ya no exista o que no sea tuyo. Tus retiros están en Retirar.';

  static const noSePidioOtro = 'No pedimos otro retiro';

  static const recientes = 'Tus últimos retiros';
  static const recientesNoLeidos = 'No pudimos leer tus retiros.';
}
