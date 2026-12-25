/// Textos de pagar a un negocio con su QR (CU-12). Dicen a quién y cuánto antes de pagar, y
/// solo hablan en pasado con la respuesta del servidor en la mano (regla 91.3).
abstract final class TextosDePago {
  static const pagar = 'Pagar';
  static const para = 'Para';
  static const leyendo = 'Leyendo el cobro';
  static const vasAPagarA = 'Vas a pagar a';
  static const cuentaDelNegocio = 'Cuenta';
  static const sinNombre = 'Cobro sin nombre';
  static const sinNombreAviso = 'Confirmá a quién le pagás';
  static String sinNombreDetalle(String cuenta) =>
      'El QR no trae el nombre. Preguntale a quien cobra si su cuenta es $cuenta.';
  static const concepto = 'Concepto';
  static const importe = 'Importe';
  static const cuantoVasAPagar = '¿Cuánto vas a pagar?';
  static const importeLibre =
      'Este QR no trae importe: escribí el que te digan.';
  static const venceEn = 'Vencimiento:';
  static const vencido = 'Este cobro venció';
  static const vencidoDetalle =
      'No se pagó nada. Pedile a quien cobra un QR nuevo.';
  static const seDebitaAlInstante =
      'Te pedimos un código y se paga al instante. No se puede deshacer desde la app.';
  static String pagasA(String? quien, String cuenta) => quien == null
      ? 'Sin nombre: confirmá que la cuenta sea $cuenta'
      : 'Le pagás a $quien · $cuenta';
  static String pagarImporte(String importe) => 'Pagar $importe';

  static const tuSaldo = 'Tu saldo';
  static const leyendoSaldo = 'Leyendo tu saldo';
  static const saldoNoLeido =
      'No pudimos leer tu saldo. Volvé a intentarlo para poder pagar.';
  static const otraMoneda = 'Tu saldo está en otra moneda que este cobro.';
  static String teQueda(String importe) => 'Después de pagar te queda $importe';
  static String teFalta(String importe) => 'Te faltan $importe para este pago';
  static const cargarSaldo = 'Cargar saldo';

  static const motivoSinImporte = 'Escribí el importe para seguir.';
  static const motivoSinSaldo = 'No te alcanza el saldo para este pago.';
  static const motivoLeyendoSaldo = 'Estamos leyendo tu saldo.';
  static const motivoSinLeer = 'Falta leer tu saldo.';
  static const motivoOtraMoneda = 'No podés pagar en esta moneda.';

  static const noSeLeyo = 'No pudimos leer este QR';
  static const noSePago = 'El pago no se hizo';
  static const enDuda = 'No sabemos si el pago salió';
  static const enDudaDetalle =
      'Se cortó la conexión mientras pagábamos. Comprobalo acá: es el mismo pago, no se cobra dos veces.';
  static const comprobar = 'Comprobar el pago';
  static const escanearOtro = 'Escanear otro QR';
  static const sinQr = 'Escaneá el QR del negocio';
  static const sinQrDetalle =
      'Para pagar necesitamos el QR que te muestra quien cobra.';
  static const escanear = 'Escanear QR';

  static const pagado = 'Pago hecho';
  static String pagadoA(String quien) => 'Le pagaste a $quien';
  static const fecha = 'Fecha';
  static const numero = 'Número de operación';
  static const saldoDespues = 'Tu saldo ahora';
  static const listo = 'Volver a mi billetera';
}
