import 'package:aportaya_diseno/organismos/chat/tarjeta_de_ubicacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/mapas.dart';
import '../dominio/modelo.dart';
import '../estado/proveedores.dart';
import 'mapa_osm.dart';

/// La ubicación de un mensaje: mapa quieto con el punto, coordenadas en texto y
/// «Abrir en Google Maps / Apple Maps» (Apple solo en iOS).
class UbicacionDelMensaje extends ConsumerWidget {
  const UbicacionDelMensaje({super.key, required this.ubicacion});
  final Ubicacion ubicacion;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final c = ubicacion.punto;
    final abridor = ref.read(abridorDeMapasProvider);
    final esIos = Theme.of(context).platform == TargetPlatform.iOS;
    return TarjetaDeUbicacion(
      coordenadas: '${c.latitud}, ${c.longitud}',
      etiqueta: ubicacion.etiqueta,
      vistaPrevia: MapaOsm(
        centro: c,
        punto: c,
        interactivo: false,
        conTeselas: ref.watch(teselasDelMapaProvider),
        alAtribucion: () => abridor.abrir(urlDeDerechosOsm),
      ),
      onAbrirGoogleMaps: () => abridor.abrir(urlDeGoogleMaps(c)),
      onAbrirAppleMaps: esIos
          ? () => abridor.abrir(urlDeAppleMaps(c, etiqueta: ubicacion.etiqueta))
          : null,
    );
  }
}
