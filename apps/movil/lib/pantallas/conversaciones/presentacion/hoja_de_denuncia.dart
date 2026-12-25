import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/grupo_radio.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/api_de_conversaciones.dart';
import '../estado/proveedores.dart';
import '../textos.dart';

/// Abre la hoja de denuncia de un mensaje ajeno (CU-158).
Future<void> denunciar(BuildContext context, Mensaje m) async {
  final listo = await showModalBottomSheet<bool>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (_) => _HojaDeDenuncia(mensaje: m),
  );
  if ((listo ?? false) && context.mounted) {
    mostrarSnackbar(context, TextosDelChat.denunciaEnviada);
  }
}

class _HojaDeDenuncia extends ConsumerStatefulWidget {
  const _HojaDeDenuncia({required this.mensaje});
  final Mensaje mensaje;

  @override
  ConsumerState<_HojaDeDenuncia> createState() => _Estado();
}

class _Estado extends ConsumerState<_HojaDeDenuncia> {
  final _detalle = TextEditingController();
  MotivoDenuncia? _motivo;
  bool _enviando = false;
  String? _error;

  @override
  void dispose() {
    _detalle.dispose();
    super.dispose();
  }

  Future<void> _enviar() async {
    final motivo = _motivo;
    if (motivo == null || _enviando) return;
    setState(() {
      _enviando = true;
      _error = null;
    });
    final d = _detalle.text.trim();
    try {
      await ref
          .read(apiDeConversacionesProvider)
          .denunciarMensaje(
            widget.mensaje.conversacionId,
            widget.mensaje.mensajeId,
            motivo,
            detalle: d.isEmpty ? null : d,
          );
      if (mounted) Navigator.pop(context, true);
    } on FalloDelChat catch (f) {
      // Lo elegido y lo escrito se quedan (regla 95.3.3).
      if (mounted) setState(() => _error = f.mensaje);
    } finally {
      if (mounted) setState(() => _enviando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final e = _error;
    return Padding(
      padding: EdgeInsets.only(
        left: Espacio.s4,
        right: Espacio.s4,
        bottom: MediaQuery.viewInsetsOf(context).bottom + Espacio.s4,
      ),
      child: SingleChildScrollView(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              TextosDelChat.denunciarTitulo,
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: Espacio.s2),
            GrupoRadio<MotivoDenuncia>(
              opciones: TextosDelChat.motivos,
              valor: _motivo,
              onChanged: (m) => setState(() => _motivo = m),
            ),
            TextField(
              controller: _detalle,
              maxLength: 500,
              maxLines: 3,
              decoration: const InputDecoration(
                labelText: TextosDelChat.detalleOpcional,
              ),
            ),
            if (e != null)
              Semantics(
                liveRegion: true,
                child: Text(e, style: TextStyle(color: t.errTexto)),
              ),
            const SizedBox(height: Espacio.s2),
            Boton(
              texto: TextosDelChat.denunciar,
              variante: BotonVariante.peligro,
              cargando: _enviando,
              onPressed: _motivo == null || _enviando ? null : _enviar,
            ),
          ],
        ),
      ),
    );
  }
}
