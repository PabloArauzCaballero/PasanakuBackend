import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';

import '../dominio/coordenada.dart';
import '../dominio/mapas.dart';

/// Mapa de OpenStreetMap con atribución visible y User-Agent propio (política de
/// uso de teselas de OSM). `double` solo acá: el dominio habla en [Coordenada].
class MapaOsm extends StatelessWidget {
  const MapaOsm({
    super.key,
    required this.centro,
    this.punto,
    this.alTocar,
    this.alAtribucion,
    this.interactivo = true,
    this.conTeselas = true,
    this.zoom = 15,
  });

  final Coordenada centro;
  final Coordenada? punto;
  final ValueChanged<Coordenada>? alTocar;
  final VoidCallback? alAtribucion;
  final bool interactivo;

  /// `false` en pruebas y capturas: sin red, el mapa queda liso y determinista.
  final bool conTeselas;
  final double zoom;

  static LatLng _ll(Coordenada c) =>
      LatLng(c.latitudEnGrados, c.longitudEnGrados);

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final p = punto;
    return ColoredBox(
      color: t.surface2,
      child: FlutterMap(
        options: MapOptions(
          initialCenter: _ll(centro),
          initialZoom: zoom,
          interactionOptions: InteractionOptions(
            flags: interactivo ? InteractiveFlag.all : InteractiveFlag.none,
          ),
          onTap: alTocar == null
              ? null
              : (_, ll) {
                  final c = Coordenada.desdeGrados(ll.latitude, ll.longitude);
                  if (c != null) alTocar!(c);
                },
        ),
        children: [
          if (conTeselas)
            TileLayer(
              urlTemplate: urlDeTeselasOsm,
              userAgentPackageName: agenteDeTeselas,
            ),
          if (p != null)
            MarkerLayer(
              markers: [
                Marker(
                  point: _ll(p),
                  width: Espacio.s6,
                  height: Espacio.s6,
                  alignment: Alignment.topCenter,
                  child: Icon(
                    IconosDeMarca.ubicacion,
                    // Las teselas son claras en los dos temas: el rosa del oscuro se perdía.
                    color: t.rojoSolido,
                    size: Espacio.s6,
                  ),
                ),
              ],
            ),
          _Atribucion(alTocar: alAtribucion),
        ],
      ),
    );
  }
}

/// Atribución siempre visible (no un ícono que hay que abrir), como pide OSM.
class _Atribucion extends StatelessWidget {
  const _Atribucion({this.alTocar});
  final VoidCallback? alTocar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Align(
      alignment: Alignment.bottomRight,
      child: Semantics(
        link: alTocar != null,
        label: 'Datos del mapa: OpenStreetMap contributors',
        excludeSemantics: true,
        onTap: alTocar,
        child: GestureDetector(
          onTap: alTocar,
          child: ColoredBox(
            color: t.surface,
            child: Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: Espacio.s1,
                vertical: Espacio.s1 / 2,
              ),
              child: Text(
                '© OpenStreetMap contributors',
                // Con la letra al doble la atribución tapaba el mapa entero.
                textScaler: MediaQuery.textScalerOf(
                  context,
                ).clamp(maxScaleFactor: escalaDeTextoGrande),
                style: Theme.of(
                  context,
                ).textTheme.labelSmall?.copyWith(color: t.text2),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
