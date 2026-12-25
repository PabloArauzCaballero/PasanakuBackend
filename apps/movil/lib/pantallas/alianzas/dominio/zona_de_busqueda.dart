import '../../conversaciones/dominio/coordenada.dart';

/// Desde dónde y hasta qué distancia se busca. La posición viaja con **dos decimales** (~1 km):
/// la exacta de una persona no va en una dirección (regla 90.2.2, contrato 3.0.0 «UBICACION»).
/// Vive en memoria lo que dura la sesión; no se guarda.
class ZonaDeBusqueda {
  const ZonaDeBusqueda._(this.latitud, this.longitud, this.radioKm);

  /// Redondea [punto] antes de guardarlo: el exacto no queda en ningún lado.
  factory ZonaDeBusqueda.cercaDe(Coordenada punto, {required int radioKm}) =>
      ZonaDeBusqueda._(
        _dosDecimales(punto.latitud),
        _dosDecimales(punto.longitud),
        radioKm,
      );

  final String latitud;
  final String longitud;
  final int radioKm;

  /// Para volver a mostrarla en el mapa.
  Coordenada get punto => Coordenada.desdeTexto(latitud, longitud)!;

  /// `-16.49551` → `-16.50`, con enteros (nunca `double`).
  static String _dosDecimales(String grados) {
    final negativo = grados.startsWith('-');
    final partes = (negativo ? grados.substring(1) : grados).split('.');
    final decimales = partes.length > 1 ? partes[1].padRight(5, '0') : '00000';
    final total = int.parse(partes[0]) * 100000 + int.parse(decimales);
    final centesimas = (total + 500) ~/ 1000;
    final resto = '${centesimas % 100}'.padLeft(2, '0');
    final signo = negativo && centesimas > 0 ? '-' : '';
    return '$signo${centesimas ~/ 100}.$resto';
  }

  @override
  bool operator ==(Object other) =>
      other is ZonaDeBusqueda &&
      other.latitud == latitud &&
      other.longitud == longitud &&
      other.radioKm == radioKm;

  @override
  int get hashCode => Object.hash(latitud, longitud, radioKm);
}
