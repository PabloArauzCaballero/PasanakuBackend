import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/chips_de_filtro.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/puertos/ubicacion_del_dispositivo.dart';
import '../conversaciones/contenido/mapa_osm.dart';
import '../conversaciones/dominio/coordenada.dart';
import '../conversaciones/dominio/mapas.dart';
import '../conversaciones/estado/proveedores.dart';
import 'dominio/filtros_de_la_tienda.dart';
import 'mostrar_hoja.dart';
import 'opciones_de_filtros.dart';
import 'textos_de_filtros.dart';

/// La hoja «¿Cerca de dónde buscás?»: el punto se elige tocando el mapa o con el GPS (que se pide
/// recién al tocar el botón), y a qué distancia. Sin permiso el mapa sigue sirviendo. Devuelve la
/// zona ya redondeada a ~1 km; el punto exacto muere con la hoja.
class HojaDeUbicacion extends ConsumerStatefulWidget {
  const HojaDeUbicacion({super.key, required this.actual});
  final ZonaDeBusqueda? actual;

  static Future<ZonaDeBusqueda?> mostrar(
    BuildContext context,
    ZonaDeBusqueda? actual,
  ) => mostrarHojaDeLaTienda<ZonaDeBusqueda>(
    context,
    HojaDeUbicacion(actual: actual),
  );

  @override
  ConsumerState<HojaDeUbicacion> createState() => _HojaDeUbicacionState();
}

class _HojaDeUbicacionState extends ConsumerState<HojaDeUbicacion> {
  late Coordenada? _punto = widget.actual?.punto;
  late Coordenada _centro = _punto ?? centroPorOmision;
  late int _radio = widget.actual?.radioKm ?? 10;
  bool _buscando = false;
  String? _aviso;

  Future<void> _miUbicacion() async {
    setState(() {
      _buscando = true;
      _aviso = null;
    });
    final l = await ref.read(ubicacionDelDispositivoProvider).leer();
    if (!mounted) return;
    final (lat, lon) = (l.latitud, l.longitud);
    final c = lat == null || lon == null
        ? null
        : Coordenada.desdeCienMilesimas(lat, lon);
    setState(() {
      _buscando = false;
      if (c != null) {
        _punto = _centro = c;
      } else {
        _aviso = switch (l.motivo) {
          MotivoSinUbicacion.permisoDenegado ||
          MotivoSinUbicacion.permisoBloqueado => TextosDeFiltros.sinPermiso,
          _ => TextosDeFiltros.sinGps,
        };
      }
    });
  }

  void _aplicar() {
    final p = _punto;
    if (p == null) return setState(() => _aviso = TextosDeFiltros.faltaPunto);
    Navigator.of(context).pop(ZonaDeBusqueda.cercaDe(p, radioKm: _radio));
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final abridor = ref.read(abridorDeMapasProvider);
    final aviso = _aviso;
    return HojaDeConfirmacion(
      key: const ValueKey('hoja-de-ubicacion'),
      titulo: TextosDeFiltros.ubicacionTitulo,
      textoConfirmar: TextosDeFiltros.aplicar,
      onConfirmar: _aplicar,
      detalle: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            TextosDeFiltros.ubicacionPrivada,
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s3),
          ClipRRect(
            borderRadius: BorderRadius.circular(Radios.lg),
            child: SizedBox(
              height: Espacio.s7 * 4,
              child: MapaOsm(
                key: ValueKey(_centro),
                centro: _centro,
                punto: _punto,
                zoom: 12,
                conTeselas: ref.watch(teselasDelMapaProvider),
                alTocar: (c) => setState(() {
                  _punto = c;
                  _aviso = null;
                }),
                alAtribucion: () => abridor.abrir(urlDeDerechosOsm),
              ),
            ),
          ),
          const SizedBox(height: Espacio.s3),
          Boton(
            key: const ValueKey('ubicacion-gps'),
            texto: TextosDeFiltros.usarMiUbicacion,
            icono: IconosDeMarca.miUbicacion,
            cargando: _buscando,
            onPressed: _buscando ? null : _miUbicacion,
          ),
          if (aviso != null) ...[
            const SizedBox(height: Espacio.s2),
            Semantics(
              liveRegion: true,
              child: Text(
                aviso,
                key: const ValueKey('ubicacion-aviso'),
                style: Tipo.cuerpoChico.copyWith(color: t.errTexto),
              ),
            ),
          ],
          Padding(
            padding: const EdgeInsets.only(top: Espacio.s4, bottom: Espacio.s2),
            child: Text(
              TextosDeFiltros.radio,
              style: Tipo.campoEtiqueta.copyWith(color: t.text),
            ),
          ),
          ChipsDeFiltro<int>(
            opciones: [
              for (final km in OpcionesDeFiltros.radiosEnKm)
                (
                  clave: km,
                  texto: TextosDeFiltros.km(km),
                  icono: IconosDeMarca.ubicacion,
                ),
            ],
            valor: _radio,
            onChanged: (v) => setState(() => _radio = v),
          ),
        ],
      ),
    );
  }
}
