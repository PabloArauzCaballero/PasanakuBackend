import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/puertos/ubicacion_del_dispositivo.dart';
import '../../proveedores/ajustes_del_sistema.dart';
import 'contenido/mapa_osm.dart';
import 'dominio/mapas.dart';
import 'estado/hilo.dart';
import 'estado/proveedores.dart';
import 'presentacion/aviso_de_permiso.dart';
import 'textos.dart';

/// «Enviar ubicación»: «Mi ubicación» por GPS o tocar el punto en el mapa (sin
/// permiso, el mapa sigue sirviendo), texto opcional y enviar.
class PantallaDeUbicacion extends ConsumerStatefulWidget {
  const PantallaDeUbicacion({super.key, required this.conversacionId});
  final String conversacionId;

  @override
  ConsumerState<PantallaDeUbicacion> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaDeUbicacion> {
  final _etiqueta = TextEditingController();
  Coordenada _centro = centroPorOmision;
  Coordenada? _punto;
  bool _buscando = false;
  int _vista = 0;

  @override
  void dispose() {
    _etiqueta.dispose();
    super.dispose();
  }

  Future<void> _miUbicacion() async {
    setState(() => _buscando = true);
    final l = await ref.read(ubicacionDelDispositivoProvider).leer();
    if (!mounted) return;
    setState(() => _buscando = false);
    final c = l.motivo == null
        ? Coordenada.desdeCienMilesimas(l.latitud!, l.longitud!)
        : null;
    if (c != null) {
      return setState(() {
        _punto = _centro = c;
        _vista++;
      });
    }
    if (l.motivo == MotivoSinUbicacion.permisoBloqueado) {
      final ir = await avisarPermiso(
        context,
        titulo: TextosDelChat.sinUbicacion,
        explicacion: TextosDelChat.sinUbicacionDetalle,
      );
      if (ir) await ref.read(ajustesDelSistemaProvider).abrir();
      return;
    }
    mostrarSnackbar(context, TextosDelChat.sinGps);
  }

  void _enviar() {
    final p = _punto;
    if (p == null) return;
    final etiqueta = _etiqueta.text.trim();
    ref
        .read(hiloProvider(widget.conversacionId).notifier)
        .cola
        .enviar(
          tipo: TipoMensaje.ubicacion,
          ubicacion: Ubicacion(
            punto: p,
            etiqueta: etiqueta.isEmpty ? null : etiqueta,
          ),
        );
    context.pop();
  }

  @override
  Widget build(BuildContext context) {
    final p = _punto;
    final abridor = ref.read(abridorDeMapasProvider);
    return Scaffold(
      body: SafeArea(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: Espacio.s4),
              child: CabeceraDeSeccion(titulo: TextosDelChat.enviarUbicacion),
            ),
            Expanded(
              child: MapaOsm(
                key: ValueKey(_vista),
                centro: _centro,
                punto: p,
                conTeselas: ref.watch(teselasDelMapaProvider),
                alTocar: (c) => setState(() => _punto = c),
                alAtribucion: () => abridor.abrir(urlDeDerechosOsm),
              ),
            ),
            Padding(
              padding: const EdgeInsets.all(Espacio.s4),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text(
                    p == null
                        ? TextosDelChat.tocaElMapa
                        : '${p.latitud}, ${p.longitud}',
                    style: Theme.of(context).textTheme.bodyMedium,
                  ),
                  const SizedBox(height: Espacio.s3),
                  TextField(
                    controller: _etiqueta,
                    maxLength: 120,
                    decoration: const InputDecoration(
                      labelText: TextosDelChat.etiquetaOpcional,
                    ),
                  ),
                  const SizedBox(height: Espacio.s2),
                  Boton(
                    texto: TextosDelChat.miUbicacion,
                    icono: IconosDeMarca.miUbicacion,
                    cargando: _buscando,
                    onPressed: _buscando ? null : _miUbicacion,
                  ),
                  const SizedBox(height: Espacio.s2),
                  Boton(
                    texto: TextosDelChat.enviarUbicacion,
                    variante: BotonVariante.primario,
                    onPressed: p == null ? null : _enviar,
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
