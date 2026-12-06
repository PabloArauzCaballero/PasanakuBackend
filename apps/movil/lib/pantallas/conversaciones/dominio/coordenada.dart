/// Un punto del mapa tal como lo guarda el chat (D10, C10): **texto con hasta 5
/// decimales** (~1 m), nunca `double`. El contrato 0.1.0 lo exige como cadena
/// (`Ubicacion.latitud`/`longitud`) y el gate de la app prohíbe el formateo y la
/// lectura de decimales con coma flotante: se convierte con aritmética entera de cien
/// milésimas.
class Coordenada {
  const Coordenada._(this.latitud, this.longitud);

  /// Cien milésimas de grado: `-16.50000` → `-1650000`.
  static const _escala = 100000;
  static final _patronLatitud = RegExp(r'^-?\d{1,2}(\.\d{1,5})?$');
  static final _patronLongitud = RegExp(r'^-?\d{1,3}(\.\d{1,5})?$');

  /// Tal cual viaja: `"-16.50000"`.
  final String latitud;
  final String longitud;

  /// Desde el texto del servidor. `null` si no cumple el patrón del contrato o
  /// cae fuera de ±90 / ±180 (entrada hostil: no se dibuja un punto inventado).
  static Coordenada? desdeTexto(String latitud, String longitud) {
    if (!_patronLatitud.hasMatch(latitud) ||
        !_patronLongitud.hasMatch(longitud)) {
      return null;
    }
    final lat = _aEntero(latitud);
    final lon = _aEntero(longitud);
    if (lat.abs() > 90 * _escala || lon.abs() > 180 * _escala) return null;
    return Coordenada._(_aTexto(lat), _aTexto(lon));
  }

  /// Desde el GPS o el mapa (que hablan en `double`): se redondea **una vez** a 5
  /// decimales en el borde y desde ahí el dominio solo ve texto.
  static Coordenada? desdeGrados(double latitud, double longitud) {
    if (latitud.isNaN || longitud.isNaN) return null;
    final lat = (latitud * _escala).round();
    final lon = (longitud * _escala).round();
    if (lat.abs() > 90 * _escala || lon.abs() > 180 * _escala) return null;
    return Coordenada._(_aTexto(lat), _aTexto(lon));
  }

  /// Desde cien milésimas de grado (lo que da el puerto de ubicación).
  static Coordenada? desdeCienMilesimas(int latitud, int longitud) {
    if (latitud.abs() > 90 * _escala || longitud.abs() > 180 * _escala) {
      return null;
    }
    return Coordenada._(_aTexto(latitud), _aTexto(longitud));
  }

  /// Para el mapa, que necesita `double`. Es la única salida a punto flotante.
  double get latitudEnGrados => _aEntero(latitud) / _escala;
  double get longitudEnGrados => _aEntero(longitud) / _escala;

  static int _aEntero(String texto) {
    final negativo = texto.startsWith('-');
    final limpio = negativo ? texto.substring(1) : texto;
    final partes = limpio.split('.');
    final enteros = int.parse(partes[0]);
    final decimales = partes.length > 1 ? partes[1].padRight(5, '0') : '00000';
    final valor = enteros * _escala + int.parse(decimales);
    return negativo ? -valor : valor;
  }

  static String _aTexto(int cienMilesimas) {
    final signo = cienMilesimas < 0 ? '-' : '';
    final absoluto = cienMilesimas.abs();
    final enteros = absoluto ~/ _escala;
    final decimales = (absoluto % _escala).toString().padLeft(5, '0');
    return '$signo$enteros.$decimales';
  }

  @override
  bool operator ==(Object other) =>
      other is Coordenada &&
      other.latitud == latitud &&
      other.longitud == longitud;

  @override
  int get hashCode => Object.hash(latitud, longitud);

  @override
  String toString() => '$latitud,$longitud';
}
