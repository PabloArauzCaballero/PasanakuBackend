import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/api_de_conversaciones.dart';
import '../estado/proveedores.dart';
import '../textos.dart';

/// «Mostrar visto» en todos los chats (A3). Muestra lo que devuelve el servidor;
/// si falla, queda como estaba y lo dice.
Future<void> abrirVistoGlobal(BuildContext context) =>
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      builder: (_) => const _HojaDeVisto(),
    );

class _HojaDeVisto extends ConsumerStatefulWidget {
  const _HojaDeVisto();

  @override
  ConsumerState<_HojaDeVisto> createState() => _Estado();
}

class _Estado extends ConsumerState<_HojaDeVisto> {
  bool? _desactivado;
  bool _ocupado = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _pedir((api) => api.verVistoGlobalDesactivado());
  }

  Future<void> _pedir(Future<bool> Function(ApiDeConversaciones) f) async {
    setState(() {
      _ocupado = true;
      _error = null;
    });
    try {
      final v = await f(ref.read(apiDeConversacionesProvider));
      if (mounted) setState(() => _desactivado = v);
    } on FalloDelChat catch (e) {
      if (mounted) setState(() => _error = e.mensaje);
    } finally {
      if (mounted) setState(() => _ocupado = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final d = _desactivado;
    final e = _error;
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(Espacio.s4),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Interruptor(
              etiqueta: TextosDelChat.vistoGlobal,
              detalle: TextosDelChat.vistoGlobalDetalle,
              valor: d == null ? true : !d,
              onChanged: _ocupado || d == null
                  ? null
                  : (v) => _pedir(
                      (api) => api.cambiarVistoGlobal(desactivado: !v),
                    ),
            ),
            if (e != null)
              Semantics(
                liveRegion: true,
                child: Text(e, style: TextStyle(color: t.errTexto)),
              ),
          ],
        ),
      ),
    );
  }
}
