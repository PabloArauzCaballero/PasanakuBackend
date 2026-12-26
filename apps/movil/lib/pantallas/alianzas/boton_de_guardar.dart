import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/guardados.dart';
import 'dominio/oferta.dart';
import 'textos_de_la_tienda.dart';

/// Guardar y guardada: disco claro con el marcador, o disco lleno con el marcador y su tilde. No
/// es solo un cambio de color, y se distingue de un vistazo sobre cualquier foto.
const iconoDeGuardar = IconosDeMarca.guardar;
const _iconoDeGuardada = IconosDeMarca.guardado;

/// Guardar una oferta para verla después. Responde al toque y, si el servidor no lo tomó, vuelve
/// atrás y lo dice. No aparece si el servidor no informa si está guardada.
class BotonDeGuardar extends ConsumerWidget {
  const BotonDeGuardar({super.key, required this.oferta});
  final Oferta oferta;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final guardada = ref.watch(estaGuardadaProvider(oferta));
    if (guardada == null) return const SizedBox.shrink();
    final t = Tokens.of(context);
    return Semantics(
      toggled: guardada,
      child: IconButton(
        key: ValueKey('guardar-${oferta.id}'),
        tooltip: TextosDeLaTienda.guardar(oferta.titulo, guardada: guardada),
        constraints: const BoxConstraints.tightFor(
          width: Tactil.minimo,
          height: Tactil.minimo,
        ),
        padding: EdgeInsets.zero,
        onPressed: () async {
          final error = await ref
              .read(marcasDeGuardadoProvider.notifier)
              .alternar(oferta);
          if (error != null && context.mounted) {
            mostrarSnackbar(context, error.mensaje);
          }
        },
        // El dibujo mide 32 y el toque 48: no tapa la foto y no se yerra.
        icon: Container(
          width: Espacio.s6,
          height: Espacio.s6,
          decoration: BoxDecoration(
            color: guardada ? t.verdeSolido : t.surface,
            shape: BoxShape.circle,
            boxShadow: Elevacion.fila(t),
          ),
          child: Icon(
            guardada ? _iconoDeGuardada : iconoDeGuardar,
            size: Espacio.s5 - Espacio.s1,
            color: guardada ? t.sobreVerdeSolido : t.text,
          ),
        ),
      ),
    );
  }
}
