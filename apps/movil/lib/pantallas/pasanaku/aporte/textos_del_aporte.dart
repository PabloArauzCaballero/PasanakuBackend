/// Textos de la cuota a pagar (UX-M-01/M-02/M-10, R3-12/14/15/16).
abstract final class TextosDelAporte {
  static const buscando = 'Buscando tu cuota';
  static String vence(String fecha) => 'Vence el $fecha';

  /// P-22: EN_MORA o VENCIDO (también la cuota cuyo pago se reversó después de vencer).
  static String vencio(String fecha) => 'Venció el $fecha y sigue pendiente';
  static String aportarVencida(String importe, String fecha) =>
      'Aportar $importe · venció el $fecha';
  static const vencidaSigue = 'Esta cuota ya venció y todavía se puede pagar.';
  static const yaPagaste = 'Ya pagaste esta cuota';
  static const enProceso = 'Tu pago está en proceso';
  static const enProcesoDetalle =
      'Falta que se descuente de tu saldo. No hace falta que pagues de nuevo.';
  static const verComoQuedo = 'Ver cómo quedó';
  static String devolucionEnCamino(String importe) =>
      'Devolución de $importe en camino';
  static const devolucionEnCaminoDetalle =
      'Ya está aprobada. Todavía no llegó a tu billetera.';
  static const noAdmitePago = 'Esta cuota no admite pagos ahora';
  static const sinMontoPendiente = 'Esta cuota no tiene monto pendiente';
  static const sinLectura = 'Todavía no podemos leer tu cuota';
  static const noSeLeyo = 'No pudimos leer tu cuota';
  static const noEncontrada = 'No encontramos esa cuota';
  static const sinEmpezar = 'Las cuotas se abren cuando el grupo empieza';

  /// R3-27: vuelve a pedir la cuota cuando la lectura cayó.
  static const reintentar = 'Volver a intentar';
  static const enDuda = 'No sabemos si tu pago salió';
  static const enDudaDetalle =
      'No recibimos respuesta. Comprobalo acá: es el mismo pago, no se cobra dos veces.';
  static const comprobar = 'Comprobar el pago';
  static const noSalio = 'Tu pago no salió';
  static const noSalioDetalle =
      'No te cobramos nada. Ya podés pagar la cuota de nuevo.';
  static const aportarCuota = 'Pagar mi cuota';
  static String aportarProxima(String importe, String? fecha) =>
      fecha == null ? 'Aportar $importe' : 'Aportar $importe · vence el $fecha';

  /// R3-14: la consecuencia, solo con la fecha real del servidor.
  static String siNoPagas(String fecha) =>
      'Si no la pagás hasta el $fecha, la cuota queda vencida.';
  static const sinCuotaParaPagar = 'No tenés cuotas para pagar ahora';
  static const verMisGrupos = 'Ver mis grupos';

  /// R3-16: la tarjeta muestra lo que falta, no «lo fija el reglamento».
  static const teFaltaPagar = 'Te falta pagar';
  static const tuSaldo = 'Saldo disponible en tu billetera';
  static const leyendoSaldo = 'Leyendo tu saldo';
  static const saldoNoLeido =
      'No pudimos leer tu saldo. El pago igual lo valida el servidor.';
  static const billeteraInactiva =
      'Tu billetera todavía no está activa, así que no se puede pagar con saldo.';
  static String teQueda(String importe) => 'Después de pagar te queda $importe';
  static String teFalta(String importe) =>
      'Te faltan $importe para pagar esta cuota';
  static const otraMoneda = 'Tu saldo está en otra moneda que la cuota.';
  static const noTeAlcanza = 'No te alcanza el saldo para esta cuota';
  static const recargar = 'Cargar saldo';
}
