/// Aviso de una operación igual hace minutos (H7.S2.M1). Dice lo que se sabe: el importe y cuándo.
/// A quién fue no lo informa el servidor, así que no se afirma.
class TextosDePagoIgual {
  const TextosDePagoIgual._({
    required this.titulo,
    required this.siEsElMismo,
    required this.esOtro,
    required this.sinMirar,
    required this.sinMirarDetalle,
    required this.quePaso,
  });

  static const pago = TextosDePagoIgual._(
    titulo: '¿Es otro pago?',
    quePaso: _salieron,
    siEsElMismo: 'Si es el mismo pago, ya está hecho: no lo repitas.',
    esOtro: 'Sí, es otro pago',
    sinMirar: 'No pudimos revisar tus movimientos',
    sinMirarDetalle:
        'No sabemos si ya salió un pago igual. Si recién se te cerró la app, mirá tus movimientos antes de seguir.',
  );

  static const retiro = TextosDePagoIgual._(
    titulo: '¿Es otro retiro?',
    quePaso: _pediste,
    siEsElMismo:
        'Si es el mismo, no lo repitas: miralo en «Tus últimos retiros».',
    esOtro: 'Sí, es otro retiro',
    sinMirar: 'No pudimos revisar tus retiros',
    sinMirarDetalle:
        'No sabemos si ya pediste uno igual. Si recién se te cerró la app, mirá tus últimos retiros antes de seguir.',
  );

  final String titulo;
  final String siEsElMismo;
  final String esOtro;
  final String sinMirar;
  final String sinMirarDetalle;
  final String Function(String importe) quePaso;

  static String _salieron(String importe) =>
      'Ya salieron $importe de tu billetera';
  static String _pediste(String importe) => 'Ya pediste retirar $importe';

  String yaSalio(String importe, Duration hace) =>
      '${quePaso(importe)} ${_hace(hace)}.';
  static String _hace(Duration d) => switch (d.inMinutes) {
    <= 0 => 'hace menos de un minuto',
    1 => 'hace 1 minuto',
    final m => 'hace $m minutos',
  };

  static const otraTransferencia = '¿Es otra transferencia?';
  static String yaTransferiste(String importe, String a, Duration? hace) =>
      'Ya transferiste $importe a $a ${hace == null ? 'hace unos minutos' : _hace(hace)}.';
  static const siEsLaMisma =
      'Si es la misma, ya está hecha: no la repitas. Esta todavía no salió.';
  static const esOtraTransferencia = 'Sí, es otra transferencia';

  static const movimiento = 'Movimiento';
  static const seguirIgual = 'Seguir igual';
}
