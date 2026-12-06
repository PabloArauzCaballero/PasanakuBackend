import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/api_de_conversaciones.dart';
import 'estado/proveedores.dart';
import 'textos.dart';

/// «Escribir al socio»: inicia (o recupera, CU-151 devuelve la misma con 200) la
/// conversación y abre el hilo. Se bloquea mientras espera: dos toques no inician
/// dos pedidos (regla 95.3.4). Insertarlo en la página del socio y del producto es
/// H3.S3.M7 (Ola 1, `pantallas/alianzas/`), fuera de este lote.
class BotonEscribirAlSocio extends ConsumerStatefulWidget {
  const BotonEscribirAlSocio({
    super.key,
    required this.socioId,
    this.publicacionId,
    this.variante = BotonVariante.primario,
  });

  final String socioId;
  final String? publicacionId;
  final BotonVariante variante;

  @override
  ConsumerState<BotonEscribirAlSocio> createState() => _Estado();
}

class _Estado extends ConsumerState<BotonEscribirAlSocio> {
  bool _abriendo = false;

  Future<void> _abrir() async {
    if (_abriendo) return;
    setState(() => _abriendo = true);
    try {
      final c = await ref
          .read(apiDeConversacionesProvider)
          .iniciarConversacion(
            widget.socioId,
            publicacionId: widget.publicacionId,
          );
      if (!mounted) return;
      ref.invalidate(listaDeChatsProvider);
      await context.push(
        '/conversaciones/${Uri.encodeComponent(c.conversacionId)}',
      );
    } on FalloDelChat catch (f) {
      if (mounted) mostrarSnackbar(context, f.mensaje);
    } finally {
      if (mounted) setState(() => _abriendo = false);
    }
  }

  @override
  Widget build(BuildContext context) => Boton(
    texto: TextosDelChat.escribirAlSocio,
    variante: widget.variante,
    cargando: _abriendo,
    onPressed: _abriendo ? null : _abrir,
  );
}
