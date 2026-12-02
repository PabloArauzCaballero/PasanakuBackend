/// Textos de la cuota a pagar (UX-M-01/M-02/M-10).
abstract final class TextosDelAporte {
  static const buscando = 'Buscando tu cuota';
  static String vence(String fecha) => 'Vence el $fecha';
  static const deGrupo = 'Cuota de';
  static const yaPagaste = 'Ya pagaste esta cuota';
  static const sinLectura = 'Todavía no podemos leer tu cuota';
  static const noSeLeyo = 'No pudimos leer tu cuota';
  static const aportarCuota = 'Pagar mi cuota';
  static String aportarProxima(String importe, String? fecha) =>
      fecha == null ? 'Aportar $importe' : 'Aportar $importe · vence el $fecha';
  static const sinCuotaParaPagar = 'No tenés cuotas para pagar ahora';
}
