/// Los textos de pagar la cuota con QR desde el banco (CU-21).
abstract final class TextosDeLaCuotaPorQr {
  static const titulo = 'Pagar con QR';
  static const acceso = 'Pagar con QR desde mi banco';
  static const buscando = 'Preparando tu QR';
  static const etiquetaDelQr = 'QR para pagar tu cuota';
  static const vas = 'Vas a pagar';
  static const venceEn = 'Vence en';
  static const dePrueba = 'QR de prueba';
  static const comoSePaga =
      'Pagalo desde la app de tu banco. La cuota se marca pagada recién cuando '
      'el banco nos lo confirma.';
  static const yaPague = 'Ya pagué, ver cómo quedó';
  static const referencia = 'Referencia';
  static const pagada = 'Cuota pagada';
  static const pagadaDetalle = 'Recibimos la confirmación de tu pago.';
  static const pagadaEnParte = 'Recibimos tu pago';
  static String todaviaFalta(String monto) =>
      'Tu cuota cambió después de que pediste el QR: todavía debés $monto.';
  static const sinDeuda = 'No tenés nada por pagar acá';
  static const sinDeudaDetalle =
      'Esta cuota ya no tiene saldo pendiente. Revisá el estado de tu grupo.';
  static const vencido = 'El QR venció';
  static const vencidoDetalle =
      'Si todavía no pagaste, pedí uno nuevo. Si ya pagaste, no pagues de '
      'nuevo: revisá el estado de tu cuota en un momento.';
  static const anulado = 'Este QR ya no sirve';
  static const anuladoDetalle =
      'Tu cuota cambió desde que lo pedimos. No lo pagues: pedí uno nuevo.';
  static const pedirOtro = 'Pedir un QR nuevo';
  static const apagado = 'Pagar con QR no está disponible';
  static const apagadoDetalle = 'Podés pagar tu cuota con tu saldo.';
  static const volver = 'Volver a mi cuota';
}
