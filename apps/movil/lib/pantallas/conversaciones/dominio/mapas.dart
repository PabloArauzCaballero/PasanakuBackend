import 'coordenada.dart';

/// Abre una URL de mapas fuera de la app (brecha B3: el adaptador vive en el chat).
abstract interface class AbridorDeMapas {
  /// `false` si no hay app que la abra. Nunca lanza.
  Future<bool> abrir(Uri url);
}

/// Centro del mapa cuando no hay GPS ni punto elegido: La Paz (supuesto del lote,
/// registrado en el PLAN; confirmar con producto).
final centroPorOmision = Coordenada.desdeTexto('-16.50000', '-68.15000')!;

Uri urlDeGoogleMaps(Coordenada c) => Uri.https(
  'www.google.com',
  '/maps/search/',
  {'api': '1', 'query': '${c.latitud},${c.longitud}'},
);

Uri urlDeAppleMaps(Coordenada c, {String? etiqueta}) =>
    Uri.https('maps.apple.com', '/', {
      'll': '${c.latitud},${c.longitud}',
      if (etiqueta != null && etiqueta.isNotEmpty) 'q': etiqueta,
    });

/// La política de uso de teselas de OSM pide identificarse y mostrar la atribución.
const urlDeTeselasOsm = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
const agenteDeTeselas = 'bo.aportaya.app';
final urlDeDerechosOsm = Uri.https('www.openstreetmap.org', '/copyright');
