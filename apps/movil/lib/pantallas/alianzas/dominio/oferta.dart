import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';

import 'lectura_de_la_tienda.dart';

/// Una oferta de la tienda tal como la usan las pantallas: lo que ya da el contrato
/// ([PublicacionDelCatalogo]) más lo que suma el marketplace. Lo nuevo es **opcional**: si el
/// servidor no lo manda, queda vacío y la pantalla no lo inventa.
class Oferta {
  const Oferta({
    required this.base,
    this.fotos = const [],
    this.cercania,
    this.guardada,
    this.disponible = true,
  });

  /// Lee una publicación del catálogo. Un precio fuera del contrato (`^\d+\.\d{2}$`, nunca
  /// negativo) lanza: la pantalla muestra el error en vez de una cifra que nadie prometió
  /// (regla 91.1).
  factory Oferta.desde(Json j, {bool? guardada, bool disponible = true}) {
    final base = PublicacionDelCatalogo.fromJson(j);
    if (!_formaDelPrecio.hasMatch(base.precio.monto)) {
      throw const FormatException('Precio del catálogo fuera del contrato');
    }
    final marca = j['guardada'];
    return Oferta(
      base: base,
      fotos: fotosDesde(j),
      cercania: cercaniaDesde(j['cercania']),
      guardada: guardada ?? (marca is bool ? marca : null),
      disponible: disponible,
    );
  }

  static final _formaDelPrecio = RegExp(r'^\d+\.\d{2}$');

  final PublicacionDelCatalogo base;

  /// La portada primera: es la de la grilla.
  final List<String> fotos;

  /// La sucursal más cercana; solo si se buscó por ubicación.
  final Cercania? cercania;

  /// `null` = el servidor no dice si está guardada.
  final bool? guardada;

  /// `false` en un guardado que ya no está a la venta.
  final bool disponible;

  String get id => base.publicacionId;
  String get titulo => base.titulo;
  String get precio => base.precio.monto;
  String get moneda => base.precio.moneda.value;
  String get socioId => base.aliado.socioId;

  /// El código de su categoría, si el comercio la puso.
  String? get categoria => base.categoria?.codigo;
  String get socioNombre => base.aliado.nombre;
}
