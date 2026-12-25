import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/referencia_de_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// Lo que falló, arriba del formulario y anunciado a los lectores de pantalla. Sin fallo no ocupa lugar.
class AvisoDeFallo extends StatelessWidget {
  const AvisoDeFallo({super.key, required this.error, this.trazaId});
  final String? error;
  final String? trazaId;

  @override
  Widget build(BuildContext context) {
    final texto = error;
    if (texto == null) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Semantics(
            liveRegion: true,
            child: Alerta(tono: Tono.error, titulo: texto),
          ),
          ReferenciaDeError(trazaId: trazaId),
        ],
      ),
    );
  }
}
