import 'package:aportaya_diseno/atomos/grupo_radio.dart';
import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'estado/hilo.dart';
import 'estado/proveedores.dart';
import 'textos.dart';

/// Ajustes de una conversación. Cada control muestra **lo que devolvió el
/// servidor**: mientras espera queda quieto, y si falla vuelve al valor anterior y
/// lo dice (regla 95.2.3).
class PantallaDePreferencias extends ConsumerStatefulWidget {
  const PantallaDePreferencias({super.key, required this.conversacionId});
  final String conversacionId;

  @override
  ConsumerState<PantallaDePreferencias> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaDePreferencias> {
  bool _guardando = false;

  Future<void> _cambiar(
    Future<Conversacion> Function(ApiDeConversaciones, Conversacion) pedido,
  ) async {
    final c = ref.read(hiloProvider(widget.conversacionId)).value?.conversacion;
    if (c == null || _guardando) return;
    setState(() => _guardando = true);
    try {
      final nueva = await pedido(ref.read(apiDeConversacionesProvider), c);
      ref
          .read(hiloProvider(widget.conversacionId).notifier)
          .conConversacion(nueva);
    } on FalloDelChat catch (f) {
      if (mounted) mostrarSnackbar(context, f.mensaje);
    } finally {
      if (mounted) setState(() => _guardando = false);
    }
  }

  Future<Conversacion> _preferencias(
    ApiDeConversaciones api,
    Conversacion c, {
    Silencio? silencio,
    bool? visto,
  }) async {
    final p = await api.cambiarPreferencias(
      c.conversacionId,
      silencio: silencio,
      vistoDesactivado: visto,
    );
    return c.conPreferencias(p);
  }

  @override
  Widget build(BuildContext context) {
    final hilo = ref.watch(hiloProvider(widget.conversacionId));
    final activo = !_guardando;
    return Scaffold(
      body: SafeArea(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: Espacio.s4),
              child: CabeceraDeSeccion(titulo: TextosDelChat.ajustes),
            ),
            Expanded(
              child: EstadoDePantalla<EstadoDelHilo>(
                valor: hilo,
                mensajeVacio: '',
                reintentar: () =>
                    ref.invalidate(hiloProvider(widget.conversacionId)),
                exito: (s) {
                  final c = s.conversacion;
                  return ListView(
                    padding: const EdgeInsets.all(Espacio.s4),
                    children: [
                      Interruptor(
                        etiqueta: TextosDelChat.bloquear,
                        detalle: c.bloqueadaPorElOtroLado
                            ? TextosDelChat.bloqueadaPorElSocio
                            : TextosDelChat.bloquearDetalle,
                        valor: c.bloqueadaPorMi,
                        onChanged: activo
                            ? (v) => _cambiar(
                                (api, c) => v
                                    ? api.bloquear(c.conversacionId)
                                    : api.desbloquear(c.conversacionId),
                              )
                            : null,
                      ),
                      Interruptor(
                        etiqueta: TextosDelChat.mostrarVisto,
                        detalle: TextosDelChat.mostrarVistoDetalle,
                        valor: !c.preferencias.vistoDesactivado,
                        onChanged: activo
                            ? (v) => _cambiar(
                                (api, c) => _preferencias(api, c, visto: !v),
                              )
                            : null,
                      ),
                      const SizedBox(height: Espacio.s4),
                      Text(
                        TextosDelChat.silenciar,
                        style: Theme.of(context).textTheme.titleSmall,
                      ),
                      GrupoRadio<Silencio>(
                        opciones: TextosDelChat.silencios,
                        valor: c.preferencias.silencio,
                        onChanged: (v) {
                          if (v == null || !activo) return;
                          _cambiar(
                            (api, c) => _preferencias(api, c, silencio: v),
                          );
                        },
                      ),
                    ],
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }
}
