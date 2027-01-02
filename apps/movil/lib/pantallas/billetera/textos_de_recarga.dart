/// Textos de la recarga por QR (H5): cotizar antes de confirmar, seguimiento y resultado.
abstract final class TextosDeRecarga {
  static const verElCosto = 'Ver cuánto se acredita';
  static const aPagar = 'Pagás';
  static const comision = 'Comisión';
  static const impuesto = 'Impuesto';
  static const sinCosto = 'Esta recarga no tiene costo.';
  static const sinSalidas = 'Por ahora no podés sacar dinero de esta billetera';
  static const sinSalidasDetalle =
      'Si cargás, tu dinero queda guardado acá. Si lo necesitás pronto, escribile a soporte antes de cargar.';
  static const venceEn = 'El QR vence en';
  static const qrVencido = 'Este QR venció.';
  static const qrVencidoDetalle =
      'Si todavía no pagaste, generá otro. Si ya pagaste, no pagues de nuevo: lo revisamos.';
  static const laRecargaVenceEn = 'Esta recarga vence en';
  static const recargaVencida = 'Esta recarga venció.';
  static const recargaVencidaDetalle =
      'No se acreditó nada. Si ya pagaste, no pagues de nuevo: lo revisamos.';
  static const recargaReversada = 'Esta recarga se devolvió.';
  static const recargaReversadaDetalle =
      'Se había acreditado y después se deshizo: esa plata ya no está en tu saldo. Si tenés dudas, escribinos desde Ayuda.';
  static const recargaRechazada = 'No pudimos acreditar esta recarga.';
  static const recargaRechazadaDetalle =
      'El banco no confirmó el pago o el monto no coincidió. Si ya pagaste, no pagues de nuevo: una persona del equipo revisa los pagos que no coinciden.';
  static const generarOtroQr = 'Generar otro QR';
  static const subirNivel = 'Subir mi nivel de verificación';
  static const recargaNoEncontrada = 'No encontramos esa recarga';
  static const recargaNoEncontradaDetalle =
      'Puede que sea de otra persona o que ya no exista. Podés empezar una recarga nueva.';
  static const hacerOtraRecarga = 'Recargar mi billetera';
  static const cargandoLaRecarga = 'Buscando tu recarga';
  static const pagoEnRevision = 'Recibimos tu pago, lo estamos revisando.';
  static const pagoEnRevisionDetalle = 'No pagues de nuevo.';
  static const pagoAcreditado = 'Revisamos tu pago y ya está en tu saldo.';
  static const pagoAcreditadoDetalle = 'Lo ves en tus movimientos.';
  static const pagoNoCobrado = 'Revisamos tu pago: el banco no lo cobró.';
  static const pagoNoCobradoDetalle =
      'No se sumó nada a tu saldo. Si ves el cobro en tu banco, escribinos desde Ayuda.';
  static const montoRecibido = 'Lo que recibimos';
  static String comprobante(String numero) => 'Comprobante $numero';
}
