import 'dart:async';

import 'package:aportaya_diseno/organismos/chat/reproductor_de_audio.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/api_de_conversaciones.dart';
import '../dominio/reproduccion.dart';
import '../estado/proveedores.dart';
import '../presentacion/resumen.dart';

/// El audio de un mensaje: pide la URL temporal al tocar reproducir (no antes) y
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
    if (_estado.reproduciendo) return r.pausar();
    setState(() => _estado = const EstadoDeReproduccion(cargando: true));
    try {
      final m = widget.mensaje;
      final url = await ref
          .read(apiDeConversacionesProvider)
          .verAdjunto(m.conversacionId, m.adjunto!.adjuntoId);
      await r.reproducir(url);
    } on FalloDelChat catch (f) {
      if (!mounted) return;
      setState(() => _estado = const EstadoDeReproduccion());
      mostrarSnackbar(context, f.mensaje);
    }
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
