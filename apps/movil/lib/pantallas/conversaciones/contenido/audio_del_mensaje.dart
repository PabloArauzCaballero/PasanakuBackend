import 'dart:async';

import 'package:aportaya_diseno/organismos/chat/reproductor_de_audio.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/api_de_conversaciones.dart';
import '../dominio/reproduccion.dart';
import '../estado/proveedores.dart';
import '../presentacion/resumen.dart';
import '../textos.dart';

/// El audio de un mensaje: se baja al tocar reproducir (no antes), una sola vez, y
/// muestra el avance con el organismo tonto `ReproductorDeAudio`.
class AudioDelMensaje extends ConsumerStatefulWidget {
  const AudioDelMensaje({super.key, required this.mensaje});
  final Mensaje mensaje;

  @override
  ConsumerState<AudioDelMensaje> createState() => _Estado();
}

class _Estado extends ConsumerState<AudioDelMensaje> {
  ReproductorDeAudios? _reproductor;
  StreamSubscription<EstadoDeReproduccion>? _sub;
  var _estado = const EstadoDeReproduccion();
  bool _cargado = false;

  int get _duracionMs => widget.mensaje.adjunto?.duracionMs ?? 0;

  @override
  void dispose() {
    unawaited(_sub?.cancel());
    unawaited(_reproductor?.cerrar());
    super.dispose();
  }

  Future<void> _alternar() async {
    final r = _reproductor ??= ref.read(fabricaDeReproductorProvider)();
    _sub ??= r.estados.listen((e) => setState(() => _estado = e));
    if (_estado.cargando) return;
    if (_estado.reproduciendo) return r.pausar();
    if (_cargado) return r.seguir();
    setState(() => _estado = const EstadoDeReproduccion(cargando: true));
    try {
      final m = widget.mensaje;
      final a = m.adjunto!;
      final bytes = await ref
          .read(apiDeConversacionesProvider)
          .verContenidoDeAdjunto(m.conversacionId, a.adjuntoId);
      // Se fue del hilo mientras bajaba: no tiene que empezar a sonar.
      if (!mounted) return;
      await r.cargar(bytes, tipo: a.tipoDetectado);
      _cargado = true;
    } on FalloDelChat catch (f) {
      _noSuena(f.mensaje);
    } catch (_) {
      // Un archivo que este teléfono no sabe reproducir, o sin lugar donde guardarlo.
      _noSuena(TextosDelChat.audioNoSuena);
    }
  }

  void _noSuena(String porque) {
    if (!mounted) return;
    setState(() => _estado = const EstadoDeReproduccion());
    mostrarSnackbar(context, porque);
  }

  @override
  Widget build(BuildContext context) {
    final total = _duracionMs;
    final pos = _estado.posicion.inMilliseconds;
    return ReproductorDeAudio(
      duracion: duracionCorta(total),
      transcurrido: duracionCorta(pos),
      avance: total <= 0 ? 0 : pos / total,
      reproduciendo: _estado.reproduciendo,
      cargando: _estado.cargando,
      onAlternar: _alternar,
    );
  }
}
