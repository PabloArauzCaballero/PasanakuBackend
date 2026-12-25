import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../dominio/fallos.dart';
import '../textos.dart';

/// El borde de una lista paginada (tope del hilo, pie de la lista). Al aparecer
/// pide la página siguiente; mientras tanto lo dice, y si falla, dice por qué y
/// ofrece reintentar sin tapar lo ya cargado (regla 95.2).
class PaginaSiguiente extends StatefulWidget {
  const PaginaSiguiente({
    super.key,
    required this.cargar,
    required this.etiqueta,
  });

  /// Devuelve el fallo, o `null` si trajo la página.
  final Future<FalloDelChat?> Function() cargar;

  /// Qué se está cargando, para el lector de pantalla.
  final String etiqueta;

  @override
  State<PaginaSiguiente> createState() => _Estado();
}

class _Estado extends State<PaginaSiguiente> {
  FalloDelChat? _fallo;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _pedir());
  }

  Future<void> _pedir() async {
    if (!mounted) return;
    if (_fallo != null) setState(() => _fallo = null);
    final f = await widget.cargar();
    if (mounted && f != null) setState(() => _fallo = f);
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final f = _fallo;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s3),
      child: f == null
          ? Semantics(
              label: widget.etiqueta,
              liveRegion: true,
              child: const Center(child: CircularProgressIndicator()),
            )
          : Column(
              children: [
                Text(
                  f.mensaje,
                  textAlign: TextAlign.center,
                  style: Tipo.cuerpoChico.copyWith(color: t.errTexto),
                ),
                const SizedBox(height: Espacio.s2),
                Boton(texto: TextosDelChat.reintentar, onPressed: _pedir),
              ],
            ),
    );
  }
}
