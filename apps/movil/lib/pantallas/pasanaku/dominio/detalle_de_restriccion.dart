import 'package:aportaya_cliente_garantia/aportaya_cliente_garantia.dart'
    as garantia;

import '../textos.dart';

/// Si a la persona se le puede decir que pagando la levanta. Solo cuando el servidor lo
/// afirma y no queda ningún importe fuera de esa suma.
bool pagarLaLevanta(garantia.RestriccionVigente r) =>
    (r.pagarLaLevanta ?? false) &&
    r.porMoneda.isNotEmpty &&
    (r.deudaCastigada ?? const <garantia.Dinero>[]).isEmpty &&
    !(r.deudaSinConfirmar ?? false);

/// El detalle del aviso de restricción: lo que se debe, cada suma con su moneda (nunca se
/// suman monedas distintas, regla 91.1.2). «No figura un monto» solo cuando consta.
String detalleDeRestriccion(
  garantia.RestriccionVigente r,
  String Function(String monto, String moneda) importe,
) {
  String sumas(List<garantia.Dinero> lista) =>
      lista.map((d) => importe(d.monto, d.moneda.value)).join(' y ');

  final viva = r.porMoneda;
  final perdida = r.deudaCastigada ?? const <garantia.Dinero>[];
  final sinConfirmar = r.deudaSinConfirmar ?? false;
  if (pagarLaLevanta(r)) {
    return TextosPasanaku.levantaRestriccion(sumas(viva));
  }
  if (viva.isEmpty && perdida.isEmpty && !sinConfirmar) {
    return TextosPasanaku.restriccionSinMonto;
  }
  return [
    if (viva.isNotEmpty) TextosPasanaku.debes(sumas(viva)),
    if (perdida.isNotEmpty) TextosPasanaku.deudaDadaPorPerdida(sumas(perdida)),
    if (sinConfirmar) TextosPasanaku.deudaPorConfirmar,
    TextosPasanaku.comoLevantarla,
  ].join(' ');
}
