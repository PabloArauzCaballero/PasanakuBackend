import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/modelo.dart';
import '../estado/proveedores.dart';
import '../textos.dart';

/// La foto o instantánea de un mensaje: alto estable desde el ancho/alto del
/// adjunto (no empuja el hilo al cargar), texto alternativo y respaldo si falla.
class FotoDelMensaje extends ConsumerWidget {
  const FotoDelMensaje({super.key, required this.mensaje});
  final Mensaje mensaje;

  static const _ancho = Espacio.s7 * 6;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final a = mensaje.adjunto!;
    final clave = (
      conversacionId: mensaje.conversacionId,
      adjuntoId: a.adjuntoId,
    );
    final bytes = ref.watch(bytesDeAdjuntoProvider(clave));
    // Se decodifica al tamaño en que se ve: una foto de cámara entera son decenas de MB.
    final anchoReal = (_ancho * MediaQuery.devicePixelRatioOf(context)).round();
    final proporcion = (a.ancho ?? 4) / (a.alto ?? 3);
    final alt = mensaje.tipo == TipoMensaje.instantanea
        ? TextosDelChat.instantanea
        : TextosDelChat.foto;
    Widget respaldo() => Semantics(
      button: true,
      label: TextosDelChat.fotoNoCargo,
      child: InkWell(
        onTap: () => ref.invalidate(bytesDeAdjuntoProvider(clave)),
        child: Center(
          child: Text(
            TextosDelChat.fotoNoCargo,
            textAlign: TextAlign.center,
            style: TextStyle(color: t.text2),
          ),
        ),
      ),
    );
    return ConstrainedBox(
      // Tope de ancho: en escritorio la foto no ocupa más que la pantalla.
      constraints: const BoxConstraints(maxWidth: _ancho),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(Radios.md),
        child: AspectRatio(
          aspectRatio: proporcion.clamp(0.5, 2),
          child: ColoredBox(
            color: t.surface2,
            child: bytes.when(
              loading: () =>
                  Semantics(label: alt, child: const SizedBox.expand()),
              error: (_, _) => respaldo(),
              data: (b) => Image(
                image: ResizeImage(
                  ref.watch(imagenDeAdjuntoProvider)(b),
                  width: anchoReal,
                ),
                fit: BoxFit.cover,
                semanticLabel: alt,
                errorBuilder: (_, _, _) => respaldo(),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
